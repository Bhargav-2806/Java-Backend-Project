# D03-02 · Testing the Day 3 sample cases end to end

**Date:** 2026-12-09 · **Day:** 3 · **Builds on:**
[`D03-01-project-foundation-and-customer-slice.md`](D03-01-project-foundation-and-customer-slice.md) ·
**Checklist items covered:** `06-rules-checklist.md` rows — Postman/cURL evidence of `POST
/api/v1/customers` and the KYC-simulation endpoint (B), the documented error shapes actually appearing
on the wire (D), correlation id round-tripping through a real HTTP call (D).

## 1. What this note is

D03-01 explains *how* the customer + KYC slice is built. This note is about proving it actually works —
not by reading the code, but by starting the real app against the real Postgres container and firing
real HTTP requests at it with `curl`, the same way Postman would. Every case below was run against the
running app on `localhost:8080`, not simulated or guessed.

## 2. Concepts in plain words

- **Slice test vs. end-to-end test:** `CustomerControllerTest` (`@WebMvcTest`, see D03-01 §2) proves the
  controller and error handler are wired correctly *without* a database — it mocks `CustomerService`
  entirely. That's deliberately narrow. This note proves the *whole* path: HTTP → filter → controller →
  real service → real repository → a real `INSERT`/`UPDATE` in Postgres → a real JSON response. Both
  kinds of test matter; neither replaces the other. (A `CustomerServiceTest` + `CustomerControllerTest`
  pass means "the Java is wired right"; this note's curl runs mean "and it actually works against a real
  database, over real HTTP, with the exact bytes a client would see.")
- **HTTP status code families:** `2xx` = it worked (`201 Created` for "a new resource now exists",
  `200 OK` for "it worked, nothing new was created"). `4xx` = the caller's fault (`400` bad request body,
  `404` asked for something that doesn't exist, `409` conflicts with something that already exists).
  `5xx` = the server's fault, never the caller's — a well-behaved API should almost never return one
  for ordinary bad input; see §7 for where this project currently does.
- **"Known gap" vs. "bug I'm fixing":** this note documents a few cases where the *actual* response
  doesn't match what `docs/api/error-codes.md` implies it should be. I'm not fixing
  `GlobalExceptionHandler` here — that file is also what the parallel code-review thread (D03-03) is
  looking at, so changing it from two places at once would just cause merge pain. Instead, §7 writes the
  gap down precisely, and I added tests (§6) that lock in *today's* behaviour, so whoever fixes it later
  sees their fix as a clean, deliberate test change instead of a silent behaviour change nobody notices.
- **`docker compose exec db psql ...`:** this runs the `psql` command-line client *inside* the already-
  running `wallet-postgres` container (`exec` = "run one more command inside a container that's already
  up", as opposed to `run`, which would start a brand-new one). It's the fastest way to prove "the row
  really is in the table", short of opening IntelliJ's Database tool.

## 3. How I ran it

```bash
docker compose up -d                                   # db, redis, kafka, keycloak containers
docker compose ps                                       # confirm db shows "healthy"
mvn spring-boot:run -Dspring-boot.run.profiles=local     # starts the app on :8080, Flyway runs on boot
```
Flyway's startup log line (`Successfully validated 13 migrations` / `Current version of schema
"public": 13`) is itself a small piece of evidence: it means every migration file, including the Day 3
seed data (`V13`), really did run clean against this Postgres container — not just "the file exists".

Every case below is one `curl` command against `localhost:8080`, captured verbatim (status line,
headers, and body). In Postman, each is: new request → method + URL → **Body → raw → JSON** → paste the
same JSON → Send — the "How to reproduce in Postman" column just says what to paste where.

## 4. Sample cases, request → expected → actual

### 4.1 Happy path — register a customer, then verify their KYC

| Step | Request | Expected | Actual |
|------|---------|----------|--------|
| Create | `POST /api/v1/customers`<br>`{"fullName":"Juan Dela Cruz","email":"juan.test03@example.test","phone":"+639171234501"}` | `201`, `Location` header, `kycStatus:"PENDING"`, `eligible:false` | **Matched.** `201`, `Location: /api/v1/customers/e38808bf-...`, body had `"kycStatus":"PENDING","eligible":false` |
| Verify KYC | `POST /api/v1/customers/{id}/kyc-decision`<br>`{"kycStatus":"VERIFIED"}` | `200`, `kycStatus:"VERIFIED"`, `eligible:true` | **Matched.** `200`, `"kycStatus":"VERIFIED","eligible":true` |

**In Postman:** request 1, copy the `id` from the response body (or the last segment of the `Location`
header) into request 2's URL in place of `{customerId}`.

Actual response body from the create call:
```json
{"id":"e38808bf-f6e4-4b3a-91e0-9e762ce2b7b0","fullName":"Juan Dela Cruz",
 "email":"juan.test03@example.test","status":"ACTIVE","kycStatus":"PENDING",
 "eligible":false,"createdAt":"2026-12-09T12:30:52.248333Z"}
```
Actual response body from the KYC call, same id:
```json
{"id":"e38808bf-f6e4-4b3a-91e0-9e762ce2b7b0","fullName":"Juan Dela Cruz",
 "email":"juan.test03@example.test","status":"ACTIVE","kycStatus":"VERIFIED",
 "eligible":true,"createdAt":"2026-12-09T12:30:52.248333Z"}
```
`eligible` flips from `false` to `true` purely because `isEligible()` (D03-01 §4) is computed fresh every
time from `status`/`kycStatus` — nothing had to update it separately.

### 4.2 KYC rejection (the other branch of the same endpoint)

A second customer, decided `REJECTED` instead of `VERIFIED`:

| Request | Expected | Actual |
|---------|----------|--------|
| `{"kycStatus":"REJECTED"}` | `200`, `kycStatus:"REJECTED"`, **`eligible:false`** (rejection is never eligible) | **Matched.** `200`, `"kycStatus":"REJECTED","eligible":false` |

This is the case most worth double-checking by hand, because it's the one where a sloppy
`isEligible()` implementation (e.g. "eligible if KYC has been *decided* at all") would wrongly return
`true`. It didn't — confirms `isEligible()` really does check `kycStatus == VERIFIED` specifically, not
"not PENDING".

### 4.3 Duplicate email / phone — 409s

| Case | Request | Expected | Actual |
|------|---------|----------|--------|
| Same email, new phone | `{"fullName":"Someone Else","email":"juan.test03@example.test","phone":"+639171234502"}` | `409 EMAIL_ALREADY_EXISTS` | **Matched.** `409`, `"errorCode":"EMAIL_ALREADY_EXISTS"`, message names the exact email |
| New email, same phone | `{"fullName":"Someone Else","email":"someone.else03@example.test","phone":"+639171234501"}` | `409 PHONE_ALREADY_EXISTS` | **Matched.** `409`, `"errorCode":"PHONE_ALREADY_EXISTS"`, message names the exact phone |

Worth noticing: the **email check runs first** (`CustomerService.createCustomer`, D03-01 §4) — if both
email *and* phone were already taken, the error would always say `EMAIL_ALREADY_EXISTS`, never
`PHONE_ALREADY_EXISTS`. That's an implementation detail a client shouldn't rely on, but it's useful to
know while debugging ("why did it say email when I changed the phone too?").

### 4.4 Validation failures — 400s

| Case | Request body | Expected | Actual `fieldErrors` |
|------|-------------|----------|----------------------|
| Blank name | `fullName:""` | `400`, `fullName` errors | `[{fullName, "size must be between 2 and 150"}, {fullName, "must not be blank"}]` — **two** errors from **one** field, because `@NotBlank` and `@Size` are independent annotations and both failed |
| Bad email | `email:"not-an-email"` | `400`, `email` error | `[{email, "must be a well-formed email address"}]` |
| Bad phone | `phone:"639171234505"` (missing `+`) | `400`, `phone` error | `[{phone, "must be E.164 format, e.g. +639171234567"}]` |
| All three wrong at once | `fullName:"", email:"not-an-email", phone:"123"` | `400`, all three fields in one response | **4 errors** across `email`, `fullName` (×2), `phone` — confirms `fieldErrors` really does collect *every* failing constraint in one response, not just the first |
| Everything missing | `{}` | `400`, all three `"must not be blank"` | **Matched exactly** |

**In Postman:** same URL as 4.1's create request, just change what's in the JSON body per row.

This matters beyond "it returns 400": a client building a form needs **every** error at once (so it can
highlight all three bad fields together), not one error per request-retry-request cycle. The "all three
wrong at once" row is the one that actually proves that.

### 4.5 Not found — 404

| Request | Expected | Actual |
|---------|----------|--------|
| `POST /api/v1/customers/00000000-0000-0000-0000-000000000000/kyc-decision`<br>`{"kycStatus":"VERIFIED"}` | `404 CUSTOMER_NOT_FOUND` | **Matched.** `404`, `"errorCode":"CUSTOMER_NOT_FOUND"`, message names the exact (made-up) id |

A syntactically valid UUID that simply doesn't exist in the table — different from §4.7's case 2, where
the path segment isn't even a valid UUID.

### 4.6 Correlation id — present, and echoed back if supplied

| Request | Expected | Actual |
|---------|----------|--------|
| Any request, no `X-Correlation-Id` header sent | Response carries a server-generated one (`corr-<uuid>`) | **Matched** on every single call above — e.g. `X-Correlation-Id: corr-8c72bd2c-fa56-4bc9-9417-be0de9acbc1b` on the §4.1 create call |
| `GET /actuator/health` with `X-Correlation-Id: my-custom-trace-id-123` | The *same* value comes back, not a new generated one | **Matched.** Response header was exactly `X-Correlation-Id: my-custom-trace-id-123` |

This is `CorrelationIdFilter` (D03-01 §2) doing exactly what it's documented to do: reuse the caller's id
if they sent one (so a client's own trace id survives the hop), otherwise mint a fresh one. It also
proves the filter runs on *every* request, not just the customer endpoints — `/actuator/health` got one
too.

**In Postman:** Headers tab → add `X-Correlation-Id` → any value → Send → check the same value is in the
response's Headers panel.

### 4.7 Gaps found: three ways to get a 500 instead of a 400

Every case below is something a careless client could genuinely send by accident (not a security probe)
— and `docs/api/error-codes.md`'s contract ("client errors are 4xx") says these should be `400`. All
three currently come back as `500 INTERNAL_ERROR` instead. See §7 for why, and what each one looks like.

| # | Request | "Should be" per the contract | Actually is |
|---|---------|------------------------------|--------------|
| 1 | `POST /api/v1/customers` with body `{not valid json` (a typo — forgot to close the brace/quote) | `400 VALIDATION_FAILED` or similar | `500 INTERNAL_ERROR` |
| 2 | `POST /api/v1/customers/not-a-uuid/kyc-decision` (pasted the wrong thing into the URL) | `400` (bad path parameter) | `500 INTERNAL_ERROR` |
| 3 | `POST /.../kyc-decision` with body `{"kycStatus":"NOT_A_STATUS"}` (typo'd the enum value) | `400 VALIDATION_FAILED` | `500 INTERNAL_ERROR` |

Separately, `{"kycStatus":null}` (the field present but explicitly `null`, as opposed to a typo'd value)
**does** correctly return `400 VALIDATION_FAILED` with `fieldErrors: [{kycStatus, "must not be null"}]`
— because that one *does* reach `@Valid`'s `@NotNull` check; it's only the "can't even deserialize the
JSON into the object in the first place" cases that skip it. See §7 for the full explanation.

## 5. Database check — did the row really land?

After the §4.1 and §4.2 calls, directly in Postgres (`docker compose exec db psql -U wallet_app -d
walletdb`):

```
SELECT id, full_name, email, phone, status, kyc_status, version, created_by, updated_by,
       created_at, updated_at
FROM customer WHERE email LIKE '%test03%' ORDER BY created_at;
```

```
                  id                  |   full_name    |           email           |     phone     | status | kyc_status | version |    created_by     |   updated_by   |          created_at           |          updated_at
--------------------------------------+----------------+---------------------------+---------------+--------+------------+---------+-------------------+----------------+-------------------------------+------------------------------
 e38808bf-f6e4-4b3a-91e0-9e762ce2b7b0 | Juan Dela Cruz | juan.test03@example.test  | +639171234501 | ACTIVE | VERIFIED   |       1 | self-registration | ops-simulation | 2026-12-09 12:30:52.248333+00 | 2026-12-09 12:30:57.89656+00
 6a7187f4-c6c0-4e18-b29f-703f8bcb605d | Maria Santos   | maria.test03@example.test | +639171234506 | ACTIVE | REJECTED   |       1 | self-registration | ops-simulation | 2026-12-09 12:31:47.814389+00 | 2026-12-09 12:31:51.49596+00
```

Four things worth noticing, each tying back to a specific D03-01 design decision:
- **`version` is `1`, not `0`:** confirms `@Version` (D03-01 §2) really does bump on the KYC `UPDATE` —
  each row went through exactly one `INSERT` (version 0) then exactly one `UPDATE` (version 1).
- **`created_by` stays `self-registration`, `updated_by` becomes `ops-simulation`:** confirms
  `decideKyc(...)` only ever touches `updatedBy`, never `createdBy` — the row still remembers who
  *registered* the customer even after someone else changed their KYC status.
- **`updated_at` > `created_at`:** `@UpdateTimestamp` (D03-01 §2) fired again on the second write, a few
  seconds after the first.
- Both rows cleaned up afterwards (`DELETE FROM customer WHERE email LIKE '%test03%'`) so this testing
  session doesn't leave synthetic rows behind in the local database — the project's "synthetic data
  only" ground rule (README) extends to "don't leave scratch rows lying around either".

## 6. Automated tests added

All of §4.1–§4.6 was already provable by `CustomerServiceTest`/`CustomerControllerTest` in some form
except the duplicate-phone, not-found, and REJECTED cases *at the controller level* (they existed only in
`CustomerServiceTest`, which doesn't prove the HTTP status/JSON shape). Added to
[`CustomerControllerTest.java`](../../src/test/java/com/walletforge/walletbackend/customer/api/CustomerControllerTest.java):

| New test | What it locks in |
|----------|-------------------|
| `createCustomer_returns400VALIDATION_FAILED_whenEmailIsNotWellFormed` | §4.4 bad-email row, at the controller |
| `createCustomer_returns400VALIDATION_FAILED_whenPhoneIsNotE164` | §4.4 bad-phone row, at the controller |
| `createCustomer_returns409PHONE_ALREADY_EXISTS_whenServiceRejectsDuplicatePhone` | §4.3's second row, at the controller (only `CustomerServiceTest` had it before) |
| `decideKyc_returns200WithUpdatedStatus_forRejected` | §4.2, at the controller |
| `decideKyc_returns400VALIDATION_FAILED_whenKycStatusIsMissing` | the `{}` / `null` case mentioned at the end of §4.7 |
| `decideKyc_returns404CUSTOMER_NOT_FOUND_whenCustomerDoesNotExist` | §4.5, at the controller (only `CustomerServiceTest` had it before) |
| `createCustomer_returns500_notYet400_whenJsonBodyIsMalformed` | §4.7 row 1 — pins today's actual (not-yet-ideal) behaviour |
| `decideKyc_returns500_notYet400_whenCustomerIdPathVariableIsNotAUuid` | §4.7 row 2 |
| `decideKyc_returns500_notYet400_whenKycStatusIsNotARecognizedEnumValue` | §4.7 row 3 |

The existing `createCustomer_returns201...` / `decideKyc_returns200...` tests were kept exactly as they
were (just renamed `decideKyc_returns200WithUpdatedStatus` → `..._forVerified` to sit next to the new
`..._forRejected` one). `mvn test` after these additions: **18/18 pass** (was 9/9 before this note).

## 7. What could go wrong (failure cases) — including the three new gaps

| Case | What the system does | Test that proves it |
|------|----------------------|---------------------|
| Blank/too-short `fullName`, bad email, non-E.164 phone | `400 VALIDATION_FAILED` with `fieldErrors` | `CustomerControllerTest#...whenFullNameIsBlank`, `#...whenEmailIsNotWellFormed`, `#...whenPhoneIsNotE164` |
| Email already registered | `409 EMAIL_ALREADY_EXISTS` | `CustomerServiceTest#...EmailAlreadyExists`, `CustomerControllerTest#...EMAIL_ALREADY_EXISTS` |
| Phone already registered | `409 PHONE_ALREADY_EXISTS` | `CustomerServiceTest#...PhoneAlreadyExists`, `CustomerControllerTest#...PHONE_ALREADY_EXISTS` |
| KYC decision for an id that doesn't exist | `404 CUSTOMER_NOT_FOUND` | `CustomerServiceTest#...CustomerNotFound`, `CustomerControllerTest#...CUSTOMER_NOT_FOUND` |
| **Malformed JSON body on either endpoint** | **`500 INTERNAL_ERROR`** — should arguably be `400` | `CustomerControllerTest#...whenJsonBodyIsMalformed` |
| **`{customerId}` path segment isn't a valid UUID** | **`500 INTERNAL_ERROR`** — should arguably be `400` | `CustomerControllerTest#...whenCustomerIdPathVariableIsNotAUuid` |
| **`kycStatus` value isn't `PENDING`/`VERIFIED`/`REJECTED`** | **`500 INTERNAL_ERROR`** — should arguably be `400` | `CustomerControllerTest#...whenKycStatusIsNotARecognizedEnumValue` |
| Any other unmapped exception | `500 INTERNAL_ERROR`, real cause only in the server log, never the response | Still not directly tested — same open item D03-01 already flagged |

**Why the three bold rows happen, in one sentence each:** `GlobalExceptionHandler` (D03-01 §2 / this
project's `@RestControllerAdvice`) only has specific handlers for `MethodArgumentNotValidException`
(bean-validation failures, the normal `400` path) and our own `ApiException` subclasses — anything else,
including `HttpMessageNotReadableException` (bad JSON, or a string that doesn't match an enum constant)
and `MethodArgumentTypeMismatchException` (a path variable of the wrong type), falls to the generic
`Exception` handler, which is hardcoded to `500`. The fix (not made here, see §2's "known gap" note)
would be adding one or two more specific `@ExceptionHandler` methods for those two exception types,
mapping them to `400 VALIDATION_FAILED` the same way `MethodArgumentNotValidException` already is.

## 8. Reviewer questions I should be able to answer

1. Q: Why does `decideKyc("REJECTED")` still show `eligible:false`, and what *would* make it `true`? —
   **My answer:** _fill in after re-reading `Customer.isEligible()` (D03-01 §4) without looking._
2. Q: In §4.3, if a request's email *and* phone are both already taken, which error comes back, and
   why that one specifically? — **My answer:** _fill in — trace the order of the two `if` checks in
   `CustomerService.createCustomer`._
3. Q: Why does `{"kycStatus":null}` return `400` but `{"kycStatus":"NOT_A_STATUS"}` return `500`, when
   both are "the value is wrong"? — **My answer:** _fill in — think about *when* each one fails: before
   or after the request body has successfully turned into a `KycDecisionRequest` object._
4. Q: What's the smallest change to `GlobalExceptionHandler` that would turn all three §4.7 gaps into
   `400`s instead of `500`s? — **My answer:** _fill in — name the two exception types from §7's last
   paragraph._

## 9. Still confusing / to revisit

- The three §4.7 gaps are real and worth fixing, but deliberately left alone here so this testing pass
  and the parallel D03-03 code-review pass don't both edit `GlobalExceptionHandler` at the same time.
  Whoever picks it up next has three ready-made failing-if-fixed tests to flip green.
- `docs/api/error-codes.md` should be checked for whether it already names specific error codes for
  "malformed request body" / "malformed path parameter" — if it does, the fix should use those exact
  codes, not an invented one.
- Not yet tested: what happens if the **same** `curl`/Postman request is sent twice in a row with the
  exact same email+phone (simulating a client's "did that go through?" retry after a slow network).
  §4.3's row already shows the *second* call gets a clean `409`, which the Day 3 API contract
  (`docs/api/api-contract.md` §1) calls "itself a safe, informative response" — but it's worth
  deliberately re-confirming once idempotency keys exist on other endpoints, so the contrast is clear.

## 10. AI usage for this task

Claude (this session) started the existing `docker-compose.yml` stack and the app itself locally (no
code changes needed to do either), ran every request in §4 by hand with `curl` against the live app,
queried Postgres directly via `docker compose exec db psql` for §5, and added the nine tests in §6 to
`CustomerControllerTest.java` after finding the three gaps in §4.7/§7 through manual exploration (not
something read from a requirements doc). `mvn test` was run after each change to confirm 18/18 still
pass. Also copied into `docs/ai-usage-log.md`.
