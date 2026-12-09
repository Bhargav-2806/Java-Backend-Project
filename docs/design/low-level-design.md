# Low-Level Design (LLD)

## Digital Wallet and Fund Transfer Backend

**Day:** 1 · This is where business rules get precise enough to code from. Diagrams referenced here are
in [`../05-architecture-and-diagrams.md`](../05-architecture-and-diagrams.md).

---

## 1. Money handling rules

- Type: `java.math.BigDecimal`. Never `float`/`double` for amounts.
- Column type: `NUMERIC(19,2)` — 19 total digits, 2 after the decimal point.
- Scale: every stored and returned amount has **exactly 2 decimal places**.
- Rounding: if a calculation produces more than 2 decimals internally (there shouldn't be many cases in
  this project since we don't do FX), round with `RoundingMode.HALF_EVEN`.
- **Input amounts are never silently rounded.** If a customer sends `10.555`, we reject with
  `400 INVALID_AMOUNT`, scale must be ≤ 2. This avoids ever moving an amount the customer didn't intend.
- Amounts must be **strictly positive** (`> 0.00`) for top-ups and transfers. Zero-amount transfers are
  rejected (`400 INVALID_AMOUNT`).
- Compare amounts with `compareTo`, never `equals` (`1.0` vs `1.00` are `equals`-unequal but
  `compareTo`-equal).
- A `Money` value object (record) wraps `BigDecimal amount` + `String currency` and enforces scale in its
  compact constructor, so an invalid amount can't even be constructed.

## 2. Customer rules

| Rule | Detail |
|------|--------|
| Uniqueness | `email` and `phone` are each unique across customers |
| Status | `ACTIVE`, `SUSPENDED`, `CLOSED`. Only `ACTIVE` customers can create wallets or transact. |
| KYC status | `PENDING` (default), `VERIFIED`, `REJECTED`. Only `VERIFIED` customers can create a wallet. |
| KYC simulation | An Operations/Admin-only endpoint (or a seed-data script) flips KYC status — no real document check. |
| Eligibility | Computed as `status == ACTIVE && kycStatus == VERIFIED`; exposed as a read-only field so the API doesn't force clients to re-derive it. |

## 3. Wallet rules

| Rule | Detail |
|------|--------|
| One wallet per currency | Unique constraint on `(customer_id, currency)` |
| Status | `ACTIVE`, `FROZEN`, `CLOSED`. Only `ACTIVE` wallets can be debited or credited. A `FROZEN` wallet can still be viewed. |
| Initial balance | `0.00` |
| System wallet | Exactly one `is_system = true` wallet per currency, owned by a reserved "system" customer. It is the other side of every top-up. It is allowed to go negative in the schema (no `CHECK` on it) because it represents money flowing in from outside, but we never expose it through customer-facing APIs. |
| Balance invariant | `CHECK (balance >= 0)` for all non-system wallets — enforced in the database, not only in Java |

## 4. Top-up rules (US-B1)

1. Validate: wallet exists, belongs to caller, is `ACTIVE`; amount valid (§1); `Idempotency-Key` present.
2. Idempotency check (see §7). If a result already exists for this key, return it.
3. Create `transaction` (`TOP_UP`, `PENDING`) in its own short transaction, so there is a record even if
   the provider call that follows never returns.
4. Call the simulated funding provider **outside any DB transaction** (HTTP calls must never be inside a
   DB transaction — see `D-labs` for why).
5. **Provider confirms:** one DB transaction — debit system wallet, credit customer wallet (balanced
   ledger entries), mark `transaction.status = COMPLETED`, write outbox events (`FundsAdded`). Respond
   `201 COMPLETED`.
6. **Provider declines:** mark `FAILED`. Respond `422 TOPUP_DECLINED`. No ledger entries created.
7. **Provider times out / circuit open:** leave `PENDING`. Respond `202 Accepted {status: PENDING}`.
   A recovery job polls the provider later (week/phase 5) and finalizes to step 5 or 6 once it knows.

## 5. Transfer rules (US-B2) — the critical operation

### 5.1 Validation (before taking any lock)
- Both wallets exist; source wallet belongs to caller (or caller is Operations/Admin).
- Both wallets `ACTIVE`.
- Same currency (no FX in this project).
- `sourceWalletId != destinationWalletId`.
- Amount valid (§1) and `<=` the wallet's configured per-transaction limit.
- `Idempotency-Key` present and checked (§7).

### 5.2 Locking order (deadlock-free)
Lock both wallets with `SELECT … FOR UPDATE`, **always in ascending wallet-id order**, regardless of
which is source and which is destination. If transfer A→B and transfer B→A run at the same instant, both
threads request the same two locks in the same order, so one simply waits for the other — no deadlock.

### 5.3 Inside the lock (one DB transaction)
1. Re-check wallet status and source balance (the state may have changed since validation).
2. Ask the limit module to atomically consume the daily limit (§6). If it refuses, roll back the whole
   transaction (no partial effect) and return `422 DAILY_LIMIT_EXCEEDED`.
3. Insert `transaction` (`TRANSFER`, `COMPLETED`).
4. Insert two `ledger_entry` rows sharing the same `transaction_id`: `DEBIT` source, `CREDIT`
   destination, same amount, same currency. **Balanced by construction** (one debit, one credit, equal
   amounts) — never written independently.
5. Update both wallet balances (`balance = balance - amount` / `balance = balance + amount`).
6. Insert `transfer` row, `status = COMPLETED`.
7. Insert outbox events: `TransferInitiated` (if not already sent in a pre-step), `TransferDebited`,
   `TransferCredited`, `TransferCompleted`.
8. Commit. **Only now** does the API return `201 COMPLETED`. See the sequence diagram in
   `05-architecture-and-diagrams.md` §4 for the exact step order, including the separate `INITIATED`
   pre-transaction.

### 5.4 Failure inside the lock
Any exception (insufficient funds discovered under lock, limit exceeded, DB error) rolls back the entire
transaction automatically — partial writes never survive. The transfer is then marked `FAILED` in a new,
separate transaction (so the failure itself is recorded), and the response is the matching `422`/`500`.
**A transfer must never be left `COMPLETED` with only one ledger side written** — that would mean the
atomic transaction in step 5.3 partially committed, which Postgres transactions do not allow.

### 5.5 State machine
See `05-architecture-and-diagrams.md` §5. Summary: `INITIATED → COMPLETED | FAILED`, and
`COMPLETED → REVERSED` only via a reversal.

## 6. Daily limit rules (US-C1)

- `wallet_limit(wallet_id, per_txn_limit, daily_limit)` — one row per wallet, admin-configurable.
- `daily_limit_usage(wallet_id, usage_date, used_amount)` — composite primary key `(wallet_id,
  usage_date)`. `usage_date` is the current date in **Asia/Kolkata** at the moment of the transfer.
- Consuming the limit is **one atomic SQL statement**, not a read-then-write:
  ```sql
  INSERT INTO daily_limit_usage (wallet_id, usage_date, used_amount)
  VALUES (:walletId, :today, :amount)
  ON CONFLICT (wallet_id, usage_date)
  DO UPDATE SET used_amount = daily_limit_usage.used_amount + :amount
  WHERE daily_limit_usage.used_amount + :amount <= (
      SELECT daily_limit FROM wallet_limit WHERE wallet_id = :walletId
  )
  RETURNING used_amount;
  ```
  If this statement affects zero rows, the limit would be exceeded — the caller rolls back and returns
  `422 DAILY_LIMIT_EXCEEDED`. Because the `WHERE` condition and the increment happen in the same
  statement, two concurrent transfers can never both "see" room and both succeed when only one should.
- "Reset" needs no cron job: a new day simply has no row yet, so usage starts at 0 automatically.

## 7. Idempotency rules (US-B1, US-B2, US-B5 — the idempotency lab)

Applies to every unsafe POST: top-up, transfer, reverse.

1. Client sends `Idempotency-Key: <client-generated UUID>` + the request body.
2. Server computes `requestHash = SHA-256(canonical JSON body)`.
3. Try to `INSERT` into `idempotency_record (customer_id, idem_key, request_hash, status=IN_PROGRESS)`
   with a unique constraint on `(customer_id, idem_key)`.
   - **Insert succeeds:** this is a new request. Proceed with the business logic. On completion, `UPDATE`
     the row to `status=COMPLETED`, store the response status + body + resource id.
   - **Insert fails (key exists), stored hash matches:**
     - stored `status = COMPLETED` → return the stored response verbatim, do not redo the business logic.
     - stored `status = IN_PROGRESS` → return `409 Conflict, REQUEST_IN_PROGRESS` (another request with
       this key is still being processed — this is the concurrent-duplicate case).
     - stored `status = FAILED` → safe to retry: proceed with the business logic again.
   - **Insert fails (key exists), stored hash differs:** return `422
     IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY`.
4. **Expiry/retention:** `idempotency_record.expires_at = created_at + 24h`. Expired rows can be reused as
   a fresh key (cleaned up by a scheduled job) — long enough to catch client retries, short enough not to
   grow forever.
5. **Concurrency test:** fire the same key + body twice at once; exactly one does the business logic, the
   other gets the same stored response (or the 409, if it arrives first — the test asserts "exactly one
   side effect", not "which response each caller got").

## 8. Reversal rules (US-B5)

- Allowed only when the original `transfer.status = COMPLETED` and `reversal_of_transfer_id` on *any*
  transfer does not already reference it (enforced by a `UNIQUE` constraint on `reversal_of_transfer_id`,
  so a race between two reversal requests can only let one succeed).
- A reversal is a **new transfer**: source = original destination, destination = original source, same
  amount/currency, `reversal_of_transfer_id = original.id`. It goes through the exact same locking and
  ledger-writing logic as §5 — reversal is not a special code path, it's a transfer with different
  endpoints.
- If the original destination wallet no longer has enough balance (money already spent further), the
  reversal transfer fails validation like any transfer: `422 INSUFFICIENT_FUNDS_FOR_REVERSAL`.
- On success, the *original* transfer is updated to `status = REVERSED` in the same DB transaction as the
  reversal transfer's creation.

## 9. Notification rules (US-D1)

- Consumer listens to `wallet.events` and `transfer.events` topics.
- For each record: `INSERT INTO audit_log (id, actor, action, entity_type, entity_id, correlation_id,
  created_at, event_id, consumer) VALUES (..., 'EVENT_PROCESSED', aggregateType, aggregateId, ...,
  :eventId, :consumer) ON CONFLICT (event_id, consumer) WHERE event_id IS NOT NULL DO NOTHING`, check rows
  affected; if 0, it's a duplicate — skip (but still commit the Kafka offset). (Day-2 review: this dedup
  check moved from a standalone `processed_event` table into `audit_log`'s `event_id`/`consumer` columns,
  guarded by a partial unique index instead of a composite primary key.)
- If not a duplicate, in the **same transaction**, insert that `audit_log` dedup row and the
  `notification` row. This makes "already processed" and "notification created" atomic — a crash between
  them is impossible.
- Retry: on consumer exception, retry up to 3 times with backoff; after that, send to
  `<topic>.dlt` (dead-letter topic) with the failure reason attached as a header.

## 10. Reconciliation rules (US-E1)

- Scheduled job (and an on-demand admin endpoint) runs the query in
  `05-architecture-and-diagrams.md` §9 for every non-system wallet.
- For every completed `transaction`, also check `SUM(debit ledger_entry.amount) = SUM(credit
  ledger_entry.amount)` for that `transaction_id`.
- Any mismatch is inserted into `reconciliation_result` (wallet id, expected vs actual, detected_at) and
  logged at `ERROR` level with a correlation id, so it is visible as an "incident" in Phase/Week 8 drills.

## 11. Error handling

- All errors go through `@RestControllerAdvice` → the shared error body (timestamp, errorCode, message,
  path, correlationId, fieldErrors). Full catalogue: `docs/api/error-codes.md` (Day 2).
- Domain rule violations throw specific unchecked exceptions (`InsufficientFundsException`,
  `DailyLimitExceededException`, `WalletNotActiveException`, …) that the advice maps to the right HTTP
  status and error code. Controllers and repositories never decide HTTP status themselves.

## 12. Auditing

- Every entity has `createdAt`, `updatedAt` (auto-populated via JPA auditing), and where relevant
  `createdBy`/`updatedBy` (the JWT subject, or `"system"` for scheduled jobs).
- State-changing actions also write an `audit_log` row: actor, action (`TRANSFER_COMPLETED`,
  `WALLET_FROZEN`, …), entity type/id, a JSON `details` blob **with no secrets or PII beyond what's
  already public to that actor**, and the correlation id.
