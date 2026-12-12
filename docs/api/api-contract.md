# REST API Contract

## Digital Wallet and Fund Transfer Backend — `/api/v1`

**Day:** 2 · All endpoints require `Authorization: Bearer <JWT>` unless stated. Roles: `CUSTOMER`,
`OPERATIONS`, `ADMIN`. A `CUSTOMER` may only act on their own resources (object-level authorization,
checked on every endpoint below). All requests and responses are JSON. All money fields are strings
(e.g. `"500.00"`), never JSON numbers, to avoid floating-point surprises in client libraries.

Common headers:
- `Authorization: Bearer <jwt>` — required on every endpoint.
- `X-Correlation-Id` — optional on the way in (we generate one if absent); always present on the way out.
- `Idempotency-Key` — **required** on every unsafe POST (`top-ups`, `transfers`, `reverse`).

Error response shape (see `error-codes.md` for the full catalogue):
```json
{
  "timestamp": "2026-12-08T09:10:00Z",
  "errorCode": "INSUFFICIENT_FUNDS",
  "message": "Wallet balance is insufficient for this transfer.",
  "path": "/api/v1/transfers",
  "correlationId": "corr-9f31...",
  "fieldErrors": []
}
```

---

## 1. `POST /api/v1/customers`
**Purpose:** register a new customer. **Role:** none required for self-registration (or `ADMIN` if
operations creates a customer on someone's behalf — decided on Day 3 when we wire security).

**Request**
```json
{ "fullName": "Juan Dela Cruz", "email": "juan.delacruz@example.test", "phone": "+639171234567" }
```
**Validation:** `fullName` 2–150 chars; `email` valid format, unique; `phone` E.164 format, unique.

**Response `201 Created`**
```json
{ "id": "b3f1...", "fullName": "Juan Dela Cruz", "email": "juan.delacruz@example.test",
  "status": "ACTIVE", "kycStatus": "PENDING", "eligible": false, "createdAt": "2026-12-08T09:00:00Z" }
```
**Errors:** `400` invalid fields · `409 EMAIL_ALREADY_EXISTS` / `PHONE_ALREADY_EXISTS`.
**Idempotency:** not required (registration is naturally safe to retry — a repeat with the same unique
email/phone fails with `409`, which is itself a safe, informative response).
**Day-3 addition:** the response also carries `eligible` (`status == ACTIVE && kycStatus == VERIFIED`,
LLD §2) so clients don't have to re-derive it from the other two fields.

---

## 1a. `POST /api/v1/customers/kyc-decision` (Day 3 addition — KYC simulation)
**Purpose:** flip a customer's `kycStatus` with no real document check (LLD §2 "KYC simulation").
Not one of the 8 graded endpoints in this contract — added because Day 3's plan explicitly asks for a
KYC-simulation slice alongside customer creation. **Role:** none yet — Day 6 will restrict this to
`OPERATIONS`/`ADMIN` once JWT + RBAC exist; until then it is open, by design, for local testing only.

**Request**
```json
{ "customerId": "b3f1...", "kycStatus": "VERIFIED" }
```
**Day-4 change:** `customerId` moved from a `{customerId}` path segment into the body, by request —
every id-carrying endpoint in this contract now takes its id(s) in the body rather than the URL path.
**Response `200 OK`:** same shape as `POST /api/v1/customers`, with the new `kycStatus`/`eligible`.
**Errors:** `400` invalid body · `404 CUSTOMER_NOT_FOUND`.

---

## 2. `POST /api/v1/wallets`
**Purpose:** open a wallet for the caller. **Role:** `CUSTOMER` (creates own wallet) or `ADMIN`.

**Request**
```json
{ "customerId": "b3f1...", "currency": "PHP" }
```
**Day-4 addition:** `customerId` isn't in the original contract — the design assumes the caller is
identified from the JWT subject, which doesn't exist until Day 6. Until then it's a required body
field (same kind of placeholder as the KYC endpoint's explicit `customerId` body field, §1a) —
remove it here once security reads the caller from the token instead.

**Response `201 Created`**
```json
{ "id": "7ac2...", "customerId": "b3f1...", "currency": "PHP", "status": "ACTIVE", "balance": "0.00",
  "createdAt": "2026-12-08T09:01:00Z" }
```
**Errors:** `400` invalid currency · `403 KYC_NOT_VERIFIED` / `CUSTOMER_NOT_ACTIVE` ·
`409 WALLET_ALREADY_EXISTS_FOR_CURRENCY`.
**Idempotency:** not required (same reasoning as above — the unique constraint makes a retry safe).

---

## 3. `POST /api/v1/wallets/balance`
**Purpose:** view current authoritative balance. **Role:** `CUSTOMER` (own wallet), `OPERATIONS`, `ADMIN`.

**Request**
```json
{ "walletId": "7ac2..." }
```
**Day-4 change:** this was `GET /api/v1/wallets/{walletId}/balance`. By request, `walletId` moved from
the URL path into the body — which means this is now a `POST`, not a `GET`, since a `GET` request
can't reliably carry a body. It's still read-only (no state changes), just not a `GET` anymore.

**Response `200 OK`**
```json
{ "walletId": "7ac2...", "currency": "PHP", "balance": "1500.00", "status": "ACTIVE",
  "asOf": "2026-12-08T09:12:00Z" }
```
**Errors:** `403 FORBIDDEN` (not your wallet, and not staff) · `404 WALLET_NOT_FOUND`.
**Idempotency:** not applicable (read-only). **Caching:** this endpoint is backed by the Redis
cache-aside pattern (see `docs/design/redis-design.md`), invalidated on every balance-changing write.

---

## 4. `POST /api/v1/wallets/top-ups`
**Purpose:** add simulated funds. **Role:** `CUSTOMER` (own wallet).

**Request**
```json
{ "walletId": "7ac2...", "amount": "1000.00" }
```
**Day-4 change:** this was `POST /api/v1/wallets/{walletId}/top-ups`. By request, `walletId` moved
from the URL path into the body, same as every other id-carrying endpoint in this contract.
**Validation:** `amount` > 0, ≤ 2 decimal places.

**Response `201 Created`** (provider confirmed)
```json
{ "transactionId": "1a2b...", "walletId": "7ac2...", "amount": "1000.00", "currency": "PHP",
  "status": "COMPLETED", "createdAt": "2026-12-08T09:13:00Z" }
```
**Response `202 Accepted`** (provider timed out / circuit open)
```json
{ "transactionId": "1a2b...", "status": "PENDING" }
```
**Errors:** `400` invalid amount · `403 FORBIDDEN` · `422 WALLET_NOT_ACTIVE` / `TOPUP_DECLINED`.
**Idempotency:** **required.** Same key + same body replays the original response; same key + different
body → `422 IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY`; same key still processing → `409
REQUEST_IN_PROGRESS`.
**Day-4 scope note:** the `Idempotency-Key` handling above and the `202 PENDING`/`TOPUP_DECLINED`
provider-simulation paths aren't built yet — every Day-4 top-up is synchronous and always
`201 COMPLETED`. Idempotency is Day 7's lab; the simulated funding provider (and the resilience
patterns around it) is Day 10. See `docs/study/D04-01-wallet-creation-balance-topup.md`.

---

## 5. `POST /api/v1/transfers`
**Purpose:** move money between two wallets — the critical operation. **Role:** `CUSTOMER` (must own the
source wallet) or `OPERATIONS` (on a customer's behalf, logged in the audit trail).

**Request**
```json
{ "sourceWalletId": "7ac2...", "destinationWalletId": "8bd3...", "amount": "500.00" }
```
**Validation:** both wallet ids present and distinct; `amount` > 0, ≤ 2 decimals, ≤ per-transaction limit.

**Response `201 Created`**
```json
{ "transferId": "2b3c...", "transactionId": "1a2b...", "sourceWalletId": "7ac2...",
  "destinationWalletId": "8bd3...", "amount": "500.00", "currency": "PHP", "status": "COMPLETED",
  "createdAt": "2026-12-08T09:14:00Z" }
```
**Errors:** `400` invalid request · `403 FORBIDDEN` (don't own source wallet) ·
`404 WALLET_NOT_FOUND` · `422 INSUFFICIENT_FUNDS` / `WALLET_NOT_ACTIVE` / `CURRENCY_MISMATCH` /
`PER_TRANSACTION_LIMIT_EXCEEDED` / `DAILY_LIMIT_EXCEEDED`.
**Idempotency:** **required**, same rules as top-up. This is the endpoint the idempotency lab and the
20-concurrent-request concurrency lab both target. **Also returns** `429 TOO_MANY_REQUESTS` if the
Redis-backed rate limit (`docs/design/redis-design.md`) is exceeded.
**Guarantee:** never returns `COMPLETED` unless both ledger sides are committed (see LLD §5).

---

## 6. `GET /api/v1/transfers/{transferId}`
**Purpose:** look up a transfer's authoritative status. **Role:** `CUSTOMER` (party to it), `OPERATIONS`, `ADMIN`.

**Response `200 OK`**
```json
{ "transferId": "2b3c...", "status": "COMPLETED", "amount": "500.00", "currency": "PHP",
  "sourceWalletId": "7ac2...", "destinationWalletId": "8bd3...", "failureCode": null,
  "reversalOfTransferId": null, "createdAt": "2026-12-08T09:14:00Z" }
```
**Errors:** `403 FORBIDDEN` · `404 TRANSFER_NOT_FOUND` (returned instead of `403` when the caller has no
relation to it at all — see `queries-and-locking.md` Query 2).

---

## 7. `GET /api/v1/transactions`
**Purpose:** paginated, sorted, filtered transaction history for the caller.
**Role:** `CUSTOMER` (own only), `OPERATIONS`/`ADMIN` (can filter by `customerId`).

**Query params:** `page` (default 0), `size` (default 20, max 100), `sort` (default `createdAt,desc`),
`type` (`TOP_UP`|`TRANSFER`|`REVERSAL`), `status`, `fromDate`, `toDate`.

**Response `200 OK`**
```json
{ "content": [
    { "transactionId": "1a2b...", "type": "TRANSFER", "status": "COMPLETED", "amount": "500.00",
      "currency": "PHP", "createdAt": "2026-12-08T09:14:00Z" }
  ],
  "page": 0, "size": 20, "totalElements": 37, "totalPages": 2 }
```
**Errors:** `400` invalid paging/filter params.

---

## 8. `POST /api/v1/transfers/{transferId}/reverse`
**Purpose:** reverse a completed transfer. **Role:** `CUSTOMER` (party to the original) or `OPERATIONS`.

**Request:** empty body (the transfer id in the path is the whole input).

**Response `201 Created`**
```json
{ "reversalTransferId": "3c4d...", "originalTransferId": "2b3c...", "status": "COMPLETED",
  "amount": "500.00", "currency": "PHP", "createdAt": "2026-12-08T09:20:00Z" }
```
**Errors:** `403 FORBIDDEN` · `404 TRANSFER_NOT_FOUND` ·
`409 TRANSFER_ALREADY_REVERSED` ·
`422 TRANSFER_NOT_COMPLETED` / `INSUFFICIENT_FUNDS_FOR_REVERSAL`.
**Idempotency:** **required** (same `Idempotency-Key` rules — a retried reversal request must not create
two reversal transfers; the `UNIQUE(reversal_of_transfer_id)` constraint is the final backstop even if the
idempotency check were somehow bypassed).

---

## Status code summary

| Status | When |
|---|---|
| 200 | Successful GET |
| 201 | Resource created (customer, wallet, completed top-up/transfer/reversal) |
| 202 | Top-up accepted but outcome pending (provider timeout) |
| 400 | Validation failure (bad input shape/range) |
| 403 | Authenticated but not authorized for this resource (object-level or role) |
| 404 | Resource doesn't exist, or (deliberately) caller has no relation to it |
| 409 | Conflict: duplicate unique value, idempotency key in progress, already-reversed transfer |
| 422 | Request is well-formed but violates a business rule (funds, limits, status, currency) |
| 429 | Rate limit exceeded (transfer endpoint only, Redis-backed) |
| 500 | Unexpected server error (never leaks a stack trace — see `error-codes.md`) |

## Postman collection (Day 3 onward)
As each endpoint is implemented, we add a matching request to `postman/wallet.postman_collection.json`
with a realistic example for every success and error case above, and an environment file with no secrets
(variables reference `{{baseUrl}}`, `{{accessToken}}`, etc., values set locally by each user).
