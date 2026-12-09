# Sample Queries, Transaction Boundaries and Locking

## Digital Wallet and Fund Transfer Backend

**Day:** 2 · The five most important queries (create/update, lookup, history, reporting,
reconciliation), plus the exact transaction boundary and locking strategy for each critical operation.
All examples assume PostgreSQL 16. `transaction` table is written as `wallet_transaction` here to avoid
any confusion with the SQL keyword — final name decided when we write the Flyway migration.

---

## 1. The five most important queries

### Query 1 — Create/update: post a balanced transfer (the core write)
```sql
BEGIN;
-- Lock both wallets in ascending id order (deadlock-free), regardless of direction
SELECT id, balance, status, currency
FROM wallet
WHERE id IN (:sourceWalletId, :destinationWalletId)
ORDER BY id
FOR UPDATE;

-- (application checks status/currency/balance/limits here, in Java)

INSERT INTO wallet_transaction (id, type, status, amount, currency, correlation_id, created_at)
VALUES (:txnId, 'TRANSFER', 'COMPLETED', :amount, :currency, :correlationId, now());

INSERT INTO ledger_entry (id, transaction_id, wallet_id, direction, amount, currency, balance_after, created_at)
VALUES
  (:entry1Id, :txnId, :sourceWalletId, 'DEBIT',  :amount, :currency, :sourceBalanceAfter, now()),
  (:entry2Id, :txnId, :destinationWalletId, 'CREDIT', :amount, :currency, :destBalanceAfter, now());

UPDATE wallet SET balance = balance - :amount, updated_at = now() WHERE id = :sourceWalletId;
UPDATE wallet SET balance = balance + :amount, updated_at = now() WHERE id = :destinationWalletId;

INSERT INTO transfer (id, transaction_id, source_wallet_id, destination_wallet_id, amount, currency, status, created_at, updated_at)
VALUES (:transferId, :txnId, :sourceWalletId, :destinationWalletId, :amount, :currency, 'COMPLETED', now(), now());

INSERT INTO outbox_event (event_id, aggregate_type, aggregate_id, event_type, schema_version, payload, correlation_id, status, created_at)
VALUES (:eventId1, 'TRANSFER', :transferId, 'TransferDebited', 1, :payload1::jsonb, :correlationId, 'PENDING', now()),
       (:eventId2, 'TRANSFER', :transferId, 'TransferCredited', 1, :payload2::jsonb, :correlationId, 'PENDING', now()),
       (:eventId3, 'TRANSFER', :transferId, 'TransferCompleted', 1, :payload3::jsonb, :correlationId, 'PENDING', now());
COMMIT;
```
**Transaction boundary:** everything above is one `@Transactional` Spring method, `READ COMMITTED`
isolation (the Postgres and Spring default). **Locking:** pessimistic (`FOR UPDATE`) because wallets are
hot, contended rows — optimistic locking would cause frequent retries under the 20-concurrent-request
test. **Ordering by `id`** prevents the classic deadlock where A→B and B→A lock in opposite orders.

### Query 2 — Lookup: a customer's own transfer by id, with authorization
```sql
SELECT t.id, t.amount, t.currency, t.status, t.failure_code, t.created_at,
       t.source_wallet_id, t.destination_wallet_id
FROM transfer t
JOIN wallet w ON w.id = t.source_wallet_id OR w.id = t.destination_wallet_id
WHERE t.id = :transferId
  AND w.customer_id = :callerCustomerId;
```
Run inside a read-only transaction (`@Transactional(readOnly = true)`). If it returns no row, the
service returns `404` — deliberately not `403`, so we don't reveal whether the transfer id exists at all
to someone who doesn't own it.

### Query 3 — History: paginated, sorted, filtered transaction list
```sql
SELECT tx.id, tx.type, tx.status, tx.amount, tx.currency, tx.created_at
FROM wallet_transaction tx
JOIN ledger_entry le ON le.transaction_id = tx.id
JOIN wallet w ON w.id = le.wallet_id
WHERE w.customer_id = :callerCustomerId
  AND (:type IS NULL OR tx.type = :type)
  AND (:fromDate IS NULL OR tx.created_at >= :fromDate)
  AND (:toDate IS NULL OR tx.created_at < :toDate)
GROUP BY tx.id, tx.type, tx.status, tx.amount, tx.currency, tx.created_at
ORDER BY tx.created_at DESC
LIMIT :pageSize OFFSET :pageOffset;
```
Backed by `idx_ledger_wallet_created` for the join and `idx_transaction_status_type` for filtering.
Uses Spring Data's `Pageable` so the controller never builds raw SQL by hand.

### Query 4 — Reporting: daily transfer volume and average amount (ops dashboard)
```sql
SELECT date_trunc('day', created_at) AS day,
       COUNT(*)                     AS transfer_count,
       SUM(amount)                  AS total_amount,
       AVG(amount)                  AS avg_amount,
       COUNT(*) FILTER (WHERE status = 'FAILED') AS failed_count
FROM transfer
WHERE created_at >= now() - interval '30 days'
GROUP BY 1
ORDER BY 1 DESC;
```
This is one of the two queries we will run through `EXPLAIN ANALYZE` in Phase 6 (performance week),
since a 30-day scan without a supporting index on `created_at` is a realistic place to find a slow query
and fix it with an index.

### Query 5 — Reconciliation: balance vs ledger-derived balance
```sql
SELECT w.id,
       w.balance AS stored_balance,
       COALESCE(SUM(CASE WHEN le.direction = 'CREDIT' THEN le.amount ELSE -le.amount END), 0) AS ledger_balance
FROM wallet w
LEFT JOIN ledger_entry le ON le.wallet_id = w.id
WHERE w.is_system = false
GROUP BY w.id, w.balance
HAVING w.balance <> COALESCE(SUM(CASE WHEN le.direction = 'CREDIT' THEN le.amount ELSE -le.amount END), 0);
```
(Same query shown in `05-architecture-and-diagrams.md` §9 — repeated here because it's one of the five
required queries.) This is the second `EXPLAIN ANALYZE` candidate: as `ledger_entry` grows, summing per
wallet needs `idx_ledger_wallet_created` to stay fast; we'll measure before and after.

---

## 2. Transaction boundaries and locking, operation by operation

| Operation | Transaction boundary | Locking | Isolation |
|---|---|---|---|
| Create customer | One `@Transactional` method, single INSERT | None needed (no contention on a new row) | READ COMMITTED |
| Create wallet | One `@Transactional` method: check customer eligibility, INSERT wallet, INSERT wallet_limit | None needed | READ COMMITTED |
| Top-up (confirm step) | One `@Transactional` method: INSERT entries, UPDATE both balances, UPDATE transaction, INSERT outbox | `SELECT ... FOR UPDATE` on system wallet + customer wallet (ordered) | READ COMMITTED |
| **Transfer** | One `@Transactional` method for the money movement (see Query 1); a **separate**, earlier transaction records `INITIATED` so there is a record even if the main one fails to start | `SELECT ... FOR UPDATE` on both wallets, ordered by id | READ COMMITTED |
| Reversal | Same shape as transfer, plus an `UPDATE transfer SET status='REVERSED'` on the original in the same transaction | `FOR UPDATE` on both wallets (ordered) + the unique constraint on `reversal_of_transfer_id` as a second guard | READ COMMITTED |
| Daily limit consumption | Nested inside the transfer's transaction (not its own) | No separate lock needed — the atomic `INSERT ... ON CONFLICT ... WHERE` (LLD §6) is itself race-free without row locking | READ COMMITTED |
| Idempotency record | Its own short transaction, committed *before* the business logic starts, so a concurrent duplicate sees it immediately | `UNIQUE (customer_id, idem_key)` constraint does the work — no explicit lock | READ COMMITTED |
| Outbox publish | Publisher's own transaction: `SELECT ... FOR UPDATE SKIP LOCKED` on pending rows, so multiple publisher instances never double-send the same row | `FOR UPDATE SKIP LOCKED` | READ COMMITTED |
| Notification consume | One transaction per message: INSERT dedup row into `audit_log` (event_id, consumer) + INSERT `notification` | Partial unique index `audit_log(event_id, consumer) WHERE event_id IS NOT NULL` does the dedup; no row lock on wallets (notification never touches them) | READ COMMITTED |
| Reconciliation job | Read-only transaction for the scan; any mismatch is written in its own short transaction | None (reads are consistent within one snapshot) | READ COMMITTED |

### Why `READ COMMITTED` and not something stricter
Postgres's default, `READ COMMITTED`, is enough here because every write path that must not race
(balance updates, limit consumption, reversal uniqueness) uses an **explicit lock or an atomic
conditional write**, not a plain read-then-write under a weaker isolation level. Serializable isolation
would add retry complexity and overhead we don't need once the locking above is in place — but we'll
demonstrate in the concurrency lab (Phase/Day 6) exactly what goes wrong *without* the lock, to prove the
choice is deliberate, not accidental.

### Why a DB transaction can't include the Kafka publish or the provider HTTP call
A database transaction can only guarantee atomicity for things the database controls. Kafka and HTTP
calls are external systems with their own failure modes (network partition, broker unavailable) that a
`ROLLBACK` cannot undo. If we "published" inside the DB transaction and the transaction later rolled back,
we'd have sent an event for something that never happened. That's exactly the **dual-write problem** the
outbox pattern exists to solve (see `05-architecture-and-diagrams.md` §7): write the *intent* in the same
transaction, publish the actual message afterwards, separately.

## 3. Connection pool starting point (detail in Phase 6)
HikariCP default pool size `10` for local development; sized properly against Postgres `max_connections`
and measured load in the performance week, not guessed upfront.
