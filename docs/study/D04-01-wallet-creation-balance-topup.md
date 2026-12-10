# D04-01 · Wallet creation, balance view, top-up

**Date:** 2026-12-10 · **Day:** 4 · **Checklist items covered:** `06-rules-checklist.md` rows
B/`POST /api/v1/wallets`, B/`GET /api/v1/wallets/{walletId}/balance`,
B/`POST /api/v1/wallets/{walletId}/top-ups`, B/Balanced ledger, B/APIs return authoritative state,
D/BigDecimal with explicit scale and rounding.

## 1. What we built

The `wallet` module (create wallet, view balance), a first slice of the `ledger` module (top-up —
the system wallet crediting a customer wallet, with balanced ledger entries), a first slice of the
`limit` module (the default per-wallet limit row created alongside a new wallet), and a shared
`Money` value object that enforces the project's money rules everywhere amounts are handled.

## 2. Concepts in plain words

- **Why top-up's code lives in `ledger`, not `wallet`.** `docs/04-folder-structure.md` assigns
  "top-up" to the `ledger` module (alongside transfer, transaction, ledger_entry, reversal), even
  though its URL is `/api/v1/wallets/{walletId}/top-ups`. A URL path and a Java package don't have
  to agree — the URL describes the *resource* (a wallet's top-ups), the package describes *who
  owns the business logic* (ledger, because top-up's real job is writing a balanced debit/credit
  pair, the same job transfer will do next week). `TopUpController` lives in `ledger.api`;
  `WalletController` (create wallet, view balance) lives in `wallet.api`.
- **Module boundaries, for real this time.** `wallet` is not allowed to reach into `customer`'s
  repository to check KYC/eligibility, and `ledger` is not allowed to reach into `wallet`'s
  repository to lock rows or update a balance — both go through the owning module's
  `@Service` (`CustomerService.getById`, `WalletService.lockForUpdate`/`credit`/`debit`). The
  payoff: if `wallet`'s storage ever changed (a cache, a different table), nothing outside
  `WalletService` would need to change.
- **Why `Money` throws, not validates.** Bean Validation (`@Positive`, `@Digits`) runs *before* the
  controller method, which is perfect for "the field is blank" but wrong here: `error-codes.md`
  gives bad amounts their own code, `INVALID_AMOUNT`, distinct from `VALIDATION_FAILED`. So the
  amount field carries no Bean Validation annotation at all — `Money`'s compact constructor is the
  single place that can reject an amount, and it throws the exact exception
  (`InvalidAmountException`) that produces the right error code.
- **Why the lock is one query, not two.** Top-up touches two wallets (system + customer). Locking
  them one at a time (`SELECT ... FOR UPDATE` on wallet A, then on wallet B) is exactly how two
  concurrent requests can deadlock if they lock in opposite orders. `WalletRepository.lockForUpdate`
  takes every id, **sorts them first**, then locks all of them in one
  `SELECT ... WHERE id IN (...) ORDER BY id FOR UPDATE` — this is `docs/database/queries-and-locking.md`
  Query 1, copied exactly, not reinvented.

## 3. How it flows

```mermaid
sequenceDiagram
    participant C as Client
    participant TC as TopUpController (ledger)
    participant TS as TopUpService (ledger)
    participant WS as WalletService (wallet)
    participant DB as Postgres

    C->>TC: POST /wallets/{id}/top-ups {amount}
    TC->>TS: topUp(walletId, amount)
    TS->>WS: getWallet(walletId)
    TS->>TS: new Money(amount, wallet.currency) — throws 400 if invalid
    TS->>WS: getSystemWallet(currency)
    TS->>WS: lockForUpdate([systemId, customerId])
    WS->>DB: SELECT ... WHERE id IN (...) ORDER BY id FOR UPDATE
    TS->>TS: re-check customer wallet is ACTIVE
    TS->>DB: INSERT transaction (TOP_UP, PENDING)
    TS->>WS: debit(systemWallet, amount) / credit(customerWallet, amount)
    TS->>DB: INSERT 2 ledger_entry rows (DEBIT + CREDIT)
    TS->>DB: UPDATE both wallet balances
    TS->>DB: INSERT outbox_event (FundsAdded, PENDING)
    TS->>TS: transaction.markCompleted()
    TC-->>C: 201 Created {status: COMPLETED}
```

## 4. Key code (with why)

```java
// Money.java — can never hold an invalid value, so nothing downstream has to re-check it.
public record Money(BigDecimal amount, String currency) {
    public Money {
        if (amount.scale() > 2) throw new InvalidAmountException(...); // checked BEFORE normalizing
        if (amount.signum() <= 0) throw new InvalidAmountException(...);
        amount = amount.setScale(2, RoundingMode.HALF_EVEN); // only pads zeros, never rounds away data
    }
}
```

```java
// WalletRepository.java — the exact locking query from queries-and-locking.md Query 1.
@Query(value = "SELECT * FROM wallet WHERE id IN (:ids) ORDER BY id FOR UPDATE", nativeQuery = true)
List<Wallet> lockForUpdate(@Param("ids") List<UUID> ids);
```

```java
// TopUpService.java — WalletService.lockForUpdate sorts the ids; TopUpService doesn't have to
// know or care which one is "first" — it looks each locked wallet back up by id afterwards.
List<Wallet> locked = walletService.lockForUpdate(List.of(systemWallet.getId(), customerWallet.getId()));
Wallet lockedSystemWallet = pick(locked, systemWallet.getId());
Wallet lockedCustomerWallet = pick(locked, customerWallet.getId());
```

## 5. Database changes

None — every table top-up needs (`wallet`, `wallet_limit`, `transaction`, `ledger_entry`,
`outbox_event`) was already created Day 1–2 (`V2`, `V3`, `V5`, `V6`, `V9`). Day 4 only writes Java
entities for tables that already existed; no new migration.

## 6. How to run and test it

- `mvn test -Dtest=WalletServiceTest,WalletControllerTest,TopUpServiceTest,TopUpControllerTest,MoneyTest`
  — all mocked, no database needed.
- Against the real stack (`docker compose up -d`, then `mvn spring-boot:run -Dspring-boot.run.profiles=local`):
  1. Verify a customer first (seed data has one pre-verified: `00000000-0000-0000-0000-000000000011`),
     or run `POST /api/v1/customers` then `POST /api/v1/customers/{id}/kyc-decision {"kycStatus":"VERIFIED"}`.
  2. `POST /api/v1/wallets {"customerId": "<id>", "currency": "PHP"}` → `201`, `balance: "0.00"`.
  3. `GET /api/v1/wallets/{walletId}/balance` → `200`, matches.
  4. `POST /api/v1/wallets/{walletId}/top-ups {"amount": "1000.00"}` → `201 COMPLETED`.
  5. `GET /api/v1/wallets/{walletId}/balance` again → `"1000.00"`.
  6. In `psql`: `SELECT * FROM ledger_entry ORDER BY created_at DESC LIMIT 2;` — one DEBIT (system
     wallet), one CREDIT (the new wallet), same `transaction_id`, same amount.
  7. `SELECT * FROM outbox_event WHERE event_type = 'FundsAdded';` — one `PENDING` row (nothing
     consumes it yet — that's Day 8).

## 7. What could go wrong (failure cases)

| Case | What the system does | Test that proves it |
|------|----------------------|----------------------|
| Customer not ACTIVE | `403 CUSTOMER_NOT_ACTIVE` | `WalletServiceTest.createWallet_throwsCustomerNotActive...` |
| Customer KYC not VERIFIED | `403 KYC_NOT_VERIFIED` | `WalletServiceTest.createWallet_throwsKycNotVerified...` |
| Wallet already exists for that currency | `409 WALLET_ALREADY_EXISTS_FOR_CURRENCY` | `WalletServiceTest.createWallet_throwsWalletAlreadyExists...` |
| Unknown wallet id | `404 WALLET_NOT_FOUND` | `WalletControllerTest.getBalance_returns404...`, `TopUpControllerTest.topUp_returns404...` |
| Wallet FROZEN/CLOSED | `422 WALLET_NOT_ACTIVE` | `TopUpServiceTest.topUp_throwsWalletNotActive...` |
| Amount `0`, negative, or >2 decimals | `400 INVALID_AMOUNT` | `MoneyTest`, `TopUpServiceTest.topUp_throwsInvalidAmount...` |

## 8. Reviewer questions I should be able to answer

1. Q: Why does `TopUpController` live in the `ledger` package instead of `wallet`? — **My answer:**
   the URL is wallet-shaped, but the business logic (writing a balanced debit/credit ledger pair)
   is `ledger`'s job per `docs/04-folder-structure.md` — a Java package boundary follows who owns
   the logic, not the HTTP path.
2. Q: What stops two concurrent top-ups on the same wallet from corrupting the balance? —
   **My answer:** `WalletRepository.lockForUpdate` takes a `SELECT ... FOR UPDATE` on both wallets
   (system + customer), sorted by id first so two requests can never lock in opposite orders and
   deadlock; the second request simply waits for the first transaction to commit or roll back.
3. Q: Why is the system wallet allowed to go negative but no customer wallet is? — **My answer:**
   it represents money entering the system from "outside" (the simulated top-up provider) — there's
   no real external account backing it, so a negative balance there just means "total funds added
   so far", not a bug. The DB enforces this directly: `chk_wallet_balance_non_negative CHECK
   (balance >= 0 OR is_system = true)`.
4. Q: Why doesn't top-up require an `Idempotency-Key` yet, even though the contract says it must? —
   **My answer:** idempotency is a whole mechanism (`idempotency_record`, request-hash comparison,
   `409`/`422` replay rules) that's Day 7's lab; building half of it now, without the daily-limit and
   transfer code it's designed alongside, would mean redoing it. Documented as a known, deliberate
   gap in `api-contract.md`'s "Day-4 scope note", not a silent omission.

## 9. Still confusing / to revisit

- Whether `WalletService.lockForUpdate`/`credit`/`debit` being public (callable by any module, not
  just `ledger`) should be enforced by code (an ArchUnit test, Day 11) rather than just a comment —
  revisit once transfer exists and there's a second caller to design the rule against.

## 10. AI usage for this task

Asked Claude to build Day 4 (create wallet, balance view, top-up) end to end: migrations already
existed (Day 1–2), so this was entities/repositories/services/controllers/tests across three new
modules (`wallet`, a `ledger` slice, a `limit` slice) plus the shared `Money` value object. Also
asked it to fix the Day-3 500-vs-400 bug reported in `D03-03-code-review-against-requirements.md`
§3 first. Reviewed every new file against `docs/design/low-level-design.md` §§1/3/4 and
`docs/database/queries-and-locking.md`'s locking table; ran the test classes listed in §6 myself
and worked through the Postman steps against the real stack to confirm the ledger/outbox rows.
