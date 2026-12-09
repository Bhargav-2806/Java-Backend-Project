# Error Contract and Error Code Catalogue

## Digital Wallet and Fund Transfer Backend

**Day:** 2 · Every error from the API uses this shape (built by a single
`@RestControllerAdvice` so no controller ever constructs an error body by hand):

```json
{
  "timestamp": "2026-12-08T09:10:00Z",
  "errorCode": "INSUFFICIENT_FUNDS",
  "message": "Wallet balance is insufficient for this transfer.",
  "path": "/api/v1/transfers",
  "correlationId": "corr-9f31c2a4",
  "fieldErrors": [
    { "field": "amount", "message": "must be greater than 0" }
  ]
}
```

- `timestamp` — UTC, ISO-8601.
- `errorCode` — a stable, machine-readable string from the table below (clients should branch on this,
  never on `message`).
- `message` — human-readable, safe to show a user; never a raw exception message or stack trace.
- `path` — the request path.
- `correlationId` — matches the `X-Correlation-Id` response header, and the value logged and attached to
  any related Kafka event, so one id traces the whole story.
- `fieldErrors` — populated only for `400` validation failures; empty array otherwise.

**Rule:** no response body, log line, or event payload ever contains a raw exception message, SQL
text, stack trace, JWT, or password. Domain exceptions are mapped explicitly; anything unmapped becomes a
generic `500 INTERNAL_ERROR` with a correlation id the user can report, never the raw cause.

---

## Error code catalogue

| HTTP | errorCode | Meaning | Where it can happen |
|---|---|---|---|
| 400 | `VALIDATION_FAILED` | One or more fields failed Bean Validation | Any POST |
| 400 | `INVALID_AMOUNT` | Amount is ≤ 0 or has more than 2 decimal places | top-up, transfer |
| 400 | `MISSING_IDEMPOTENCY_KEY` | Required header absent | top-up, transfer, reverse |
| 403 | `FORBIDDEN` | Caller authenticated but doesn't own/can't access this resource | any object-level check |
| 403 | `KYC_NOT_VERIFIED` | Customer KYC status isn't `VERIFIED` | create wallet |
| 403 | `CUSTOMER_NOT_ACTIVE` | Customer status isn't `ACTIVE` | create wallet, transfer |
| 404 | `CUSTOMER_NOT_FOUND` | — | any customer lookup |
| 404 | `WALLET_NOT_FOUND` | — | any wallet lookup |
| 404 | `TRANSFER_NOT_FOUND` | Also returned instead of 403 when caller has no relation at all | transfer lookup/reverse |
| 409 | `EMAIL_ALREADY_EXISTS` / `PHONE_ALREADY_EXISTS` | Unique constraint | create customer |
| 409 | `WALLET_ALREADY_EXISTS_FOR_CURRENCY` | Unique constraint | create wallet |
| 409 | `REQUEST_IN_PROGRESS` | Same idempotency key still being processed | top-up, transfer, reverse |
| 409 | `TRANSFER_ALREADY_REVERSED` | Unique constraint on `reversal_of_transfer_id` | reverse |
| 422 | `IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY` | Same key, different request hash | top-up, transfer, reverse |
| 422 | `INSUFFICIENT_FUNDS` | Source balance below the transfer amount | transfer |
| 422 | `INSUFFICIENT_FUNDS_FOR_REVERSAL` | Destination balance below the reversal amount | reverse |
| 422 | `WALLET_NOT_ACTIVE` | Source or destination wallet is `FROZEN`/`CLOSED` | top-up, transfer |
| 422 | `CURRENCY_MISMATCH` | Source and destination currencies differ | transfer |
| 422 | `PER_TRANSACTION_LIMIT_EXCEEDED` | Amount exceeds the wallet's per-transaction limit | transfer |
| 422 | `DAILY_LIMIT_EXCEEDED` | Amount would exceed the wallet's remaining daily limit | transfer |
| 422 | `TOPUP_DECLINED` | Simulated provider declined the charge | top-up |
| 422 | `TRANSFER_NOT_COMPLETED` | Trying to reverse a transfer that isn't `COMPLETED` | reverse |
| 429 | `TOO_MANY_REQUESTS` | Rate limit exceeded (Redis-backed, Phase 4) | transfer (sensitive endpoint) |
| 500 | `INTERNAL_ERROR` | Unexpected/unmapped failure — never leaks internals | any |

## HTTP timeout behaviour (API requirement)

- Every outbound call (to the simulated provider) has an explicit connect timeout (1s) and read timeout
  (2s) — see Resilience4j config, Phase 5. An unbounded outbound call is dangerous because one slow
  dependency can exhaust the server's threads/connections and take down unrelated requests.
- The API itself does not impose a hard request timeout beyond what the client sets, but any request
  waiting on the simulated provider past its timeout returns `202 PENDING` rather than hanging.
- **Day-2 review decision:** there is no `503` response anywhere in this API. A circuit-breaker-open or provider-timeout condition on top-up always degrades to `202 PENDING` (never an error status) — the honest, no-fabricated-failure behaviour the assignment's resilience table asks for, and the only outcome the business requirements and low-level design ever describe for this case.
