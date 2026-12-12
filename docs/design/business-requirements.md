# Business Requirements Document (BRD)

## Digital Wallet and Fund Transfer Backend — Assignment 3.1

**Author:** Bhargav · **Day:** 1 · **Status:** Draft for review

---

## 1. Business objective

Build a wallet backend that maintains customer wallets, balances and an auditable ledger. Customers can
add simulated funds, transfer money between wallets, inspect transactions and request reversals.
The backend is the system of record: every balance must be provable from the ledger, and a transfer is
never reported successful until both sides of it are durably recorded.

This is a **practice project** aligned to a fintech job description. It uses synthetic data only and
never touches real money, real customers or production systems.

## 2. In scope / out of scope

**In scope:** customer profile + eligibility, wallet lifecycle, top-ups (simulated), transfers between
wallets, transaction history, reversals, per-transaction and daily limits, event-driven notifications,
balance reconciliation, REST API with security, resilience and observability.

**Out of scope:** any frontend or mobile app, real payment rails, real KYC/document verification,
multi-currency conversion (see the currency decision note), Kubernetes.

## 3. Actors

| Actor | Description | Can do |
|-------|-------------|--------|
| **Customer** | The wallet owner | Create their own profile, create their own wallet(s), view own balance, top up own wallet, transfer from own wallet, view own transaction history, request reversal of their own transfer |
| **Operations** | Internal staff who support customers | View any customer/wallet/transfer for support purposes, trigger a reversal on behalf of a customer, view reconciliation results |
| **Admin** | System administrator | Everything Operations can do, plus manage limit configuration and view audit logs |

Every endpoint enforces **object-level authorization**: a Customer can only ever act on their own
resources. This is tested explicitly (see `06-rules-checklist.md`, section E.4.4).

## 4. User stories and acceptance criteria

### Epic A — Customer and wallet

**US-A1: Register as a customer**
> As a new user, I want to create a customer profile, so that I can start using the wallet service.

Acceptance criteria:
- Given valid profile details (name, email, phone), when I submit `POST /api/v1/customers`, then a
  customer is created with status `ACTIVE` and KYC status `PENDING`.
- Given an email or phone already in use, when I submit the same request, then I get `409 CONFLICT`
  with a clear error code.
- Given missing or invalid fields, when I submit the request, then I get `400 BAD_REQUEST` with
  field-level errors.

**US-A2: Open a wallet**
> As a customer, I want to open a wallet in my chosen currency, so that I can hold a balance.

Acceptance criteria:
- Given my customer status is `ACTIVE` and KYC is `VERIFIED`, when I create a wallet, then it is created
  with status `ACTIVE` and balance `0.00`.
- Given I already have a wallet in that currency, when I try to create another, then I get `409 CONFLICT`
  (one wallet per customer per currency).
- Given my KYC is `PENDING` or `REJECTED`, when I try to create a wallet, then I get `403 FORBIDDEN`
  with error code `KYC_NOT_VERIFIED`.

**US-A3: View my balance**
> As a customer, I want to see my current balance instantly, so that I know what I can spend.

Acceptance criteria:
- Given my wallet exists, when I call `POST /api/v1/wallets/balance` with `walletId` in the body
  (moved from the URL path by request, Day 4), then I get the current balance, currency and wallet status.
- Given the wallet belongs to someone else, when I call this endpoint, then I get `403 FORBIDDEN`.
- The balance shown is always **authoritative** — it reflects only committed ledger entries, never a
  pending or in-flight amount.

### Epic B — Moving money

**US-B1: Top up my wallet**
> As a customer, I want to add simulated funds to my wallet, so that I have money to transfer.

Acceptance criteria:
- Given a positive amount with at most 2 decimal places, when I call
  `POST /api/v1/wallets/top-ups` with `walletId` in the body (moved from the URL path by request, Day 4)
  and an `Idempotency-Key`, then the wallet is credited and a balanced ledger entry pair is created
  (credit customer wallet, debit the system funding wallet).
- Given the simulated provider confirms, then the response is `201 COMPLETED`.
- Given the simulated provider times out, then the response is `202 PENDING` and the wallet is **not**
  credited until confirmation arrives.
- Given I repeat the same `Idempotency-Key` with the same body, then I get back the original result,
  with no second credit.

**US-B2: Transfer money to another wallet**
> As a customer, I want to send money from my wallet to another wallet, so that I can pay someone.

Acceptance criteria:
- Given both wallets are `ACTIVE`, same currency, and my balance covers the amount and my per-transaction
  and daily limits, when I call `POST /api/v1/transfers` with an `Idempotency-Key`, then both a debit
  and a credit ledger entry are created in one atomic operation and the transfer is `COMPLETED`.
- Given my balance is insufficient, then I get `422 INSUFFICIENT_FUNDS` and **no** entries are created.
- Given the amount exceeds my per-transaction or remaining daily limit, then I get `422` with the
  matching error code and **no** entries are created.
- Given 20+ transfer requests hit my wallet at the same instant, then the balance never goes negative
  and the sum of all successful transfers never exceeds my balance.
- The API **never** returns `COMPLETED` unless both the debit and the credit are durably committed.

**US-B3: View my transaction history**
> As a customer, I want to see a paginated list of my transactions, so that I can review my activity.

Acceptance criteria:
- `GET /api/v1/transactions` supports pagination, sorting (e.g. by date) and filtering (by type, date
  range, status).
- Only my own transactions are returned.

**US-B4: Look up a specific transfer**
> As a customer, I want to check the status of a transfer I made, so that I know whether it completed.

Acceptance criteria:
- `GET /api/v1/transfers/{transferId}` returns the transfer's current authoritative status
  (`INITIATED`, `COMPLETED`, `FAILED`, `REVERSED`) with its ledger reference.

**US-B5: Reverse a transfer**
> As a customer or an operations user, I want to reverse a completed transfer, so that mistaken or
> disputed transfers can be undone without editing history.

Acceptance criteria:
- Given a transfer is `COMPLETED` and not already reversed, when I call
  `POST /api/v1/transfers/{transferId}/reverse`, then a **new** transfer is created in the opposite
  direction with its own balanced ledger entries, and the original is marked `REVERSED`.
- Given the destination wallet no longer has enough balance to reverse, then I get `422
  INSUFFICIENT_FUNDS_FOR_REVERSAL` and nothing changes.
- Given the transfer was already reversed, then a second reversal attempt returns `409 CONFLICT`
  (enforced by a unique constraint, so this holds even under concurrent requests).

### Epic C — Limits

**US-C1: Enforce spending limits**
> As the business, I want each wallet to have a per-transaction and daily limit, so that risk is bounded.

Acceptance criteria:
- Each wallet has a configurable per-transaction limit and daily limit (Admin can configure; sensible
  defaults otherwise).
- Daily usage resets at the start of each business day (`Asia/Kolkata`) without a scheduled reset job —
  each day's usage is its own row.
- Limit checks and consumption happen atomically with the transfer, so concurrent transfers can never
  jointly exceed the daily limit.

### Epic D — Notifications

**US-D1: Get notified about my wallet activity**
> As a customer, I want a notification record created for important wallet events, so that there is a
> trail I (or a future notification channel) can read.

Acceptance criteria:
- A `notification` record is created after `WalletCreated`, `FundsAdded`, `TransferCompleted`,
  `TransferFailed` and `TransferReversed` events.
- A duplicate event (delivered twice by Kafka) never creates a duplicate notification.

### Epic E — Trust and operations

**US-E1: Reconcile balances**
> As Operations, I want a job that compares each wallet's stored balance with its ledger-derived balance,
> so that any drift is caught automatically.

Acceptance criteria:
- The reconciliation job runs on demand and on a schedule, and records any mismatch with enough detail
  to investigate (`docs/database/erd.md` → `reconciliation_result`).
- No mismatches are expected in normal operation; the job's test suite proves it catches an
  artificially introduced one.

**US-E2: Investigate and audit**
> As Operations/Admin, I want an audit trail of who did what, so that disputes and incidents can be
> investigated.

Acceptance criteria:
- Every state-changing action writes an `audit_log` row with actor, action, entity and correlation id.
- No ledger entry, customer PII or secret ever appears unmasked in logs.

## 5. Non-functional requirements (summary — see HLD for detail)

- **Correctness over speed:** never report success before both ledger sides commit.
- **Security:** JWT validated (signature, issuer, audience, expiry); RBAC; object-level authorization.
- **Resilience:** timeouts, bounded retries, circuit breaker on the simulated provider; safe fallback,
  never a fabricated success.
- **Observability:** correlation id on every request and event; structured logs; metrics.
- **Auditability:** immutable ledger; audit log; AI usage log.
- **Testability:** the full business journey must be runnable from Postman without touching the database
  directly.

## 6. Assumptions (flag if wrong)

1. Single currency per wallet (PHP by default) — see `docs/study/D00-01-currency-and-login-decisions.md`.
2. "Business day" for daily limits uses `Asia/Kolkata` time (where Bhargav is building/testing), not
   `Asia/Manila` (the GCash client-context timezone) — easy to change later, it's one constant.
3. KYC is **simulated**: a status field set by an admin/test endpoint, not real document verification.
4. A customer can have more than one wallet only if each is a different currency (not relevant yet with
   single currency, but the uniqueness rule is already in the schema).
5. Reversal is only allowed on `COMPLETED` transfers, and only once.
