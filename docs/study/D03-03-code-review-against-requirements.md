# D03-03 · Code review: Day 3 code against the requirement docs

**Date:** 2026-12-09 · **Day:** 3 · **Companion to:** `D03-01-project-foundation-and-customer-slice.md`
(what was built) and `D03-02` (sample-case testing, written in a parallel thread). This note is the
third leg: does what's actually in `src/` match what `docs/design`, `docs/api`, `docs/database` and
`06-rules-checklist.md` say it should?

**Method:** read every Day-3 source file (`customer` module, `shared/error`, `shared/web`,
`WalletBackendApplication`), both test classes, all 13 Flyway migrations, `pom.xml`, and
`application*.yml`, line by line, against `business-requirements.md`, `high-level-design.md`,
`low-level-design.md`, `api-contract.md`, `error-codes.md`, `data-dictionary.md`, `erd.md`, and
`06-rules-checklist.md`. No source code was changed to produce this review — everything below is a
finding or a recommendation, not an edit.

**Bottom line:** the slice that exists (project skeleton + customer creation + KYC simulation) matches
the documented design closely and accurately. I found **one real, demonstrable gap** (malformed input
can return `500` instead of the documented `400`) and a couple of forward-looking notes worth tracking,
but nothing that contradicts a business rule or a schema. Everything else marked "not done" in
`06-rules-checklist.md` is genuinely not built yet (wallets, transfers, limits, Kafka, Redis, security)
— that's expected for Day 3, not a hidden gap.

---

## 1. What Day 3 claims to cover, and whether the code backs that up

| Area | Documented (which file) | Does the code match? |
|---|---|---|
| Java 21, Spring Boot 4.1.3, Maven | `06-rules-checklist.md` row A1 | ✅ `pom.xml` parent `4.1.3`, `<java.version>21` |
| PostgreSQL, Flyway for every schema change | HLD §7, checklist row A1/A | ✅ 13 migrations `V1`–`V13`, `ddl-auto: validate` (Hibernate never touches the schema) |
| Package name `com.walletforge.walletbackend` | HLD §10 (Day-2 decision) | ✅ every file uses it |
| Modular monolith, `customer` module owns `customer` table only | HLD §2 | ✅ `customer/{api,application,domain,infrastructure}`; no other module exists yet so nothing to leak into |
| Layered architecture, DTOs never expose entities, constructor injection | checklist row D | ✅ `CreateCustomerRequest`/`CustomerResponse`/`KycDecisionRequest` are the only things that cross the HTTP boundary; `CustomerService` and `CustomerController` both use constructor injection |
| `@RestControllerAdvice` error body shape | `error-codes.md`, checklist row D | ✅ `GlobalExceptionHandler` builds exactly `timestamp/errorCode/message/path/correlationId/fieldErrors` — see §3 below for the one gap |
| Correlation id (HTTP half only; Kafka is Day 8) | HLD §4, checklist row D | ✅ `CorrelationIdFilter`, highest precedence, MDC key `correlationId`, echoed on the response header |
| OpenAPI/Swagger | checklist row D | ✅ `OpenApiConfig` + springdoc dependency; Postman collection correctly still empty (not started) |
| Audit columns | checklist row D | ✅ `created_at/updated_at/created_by/updated_by` on `customer`, auto-populated via `@CreationTimestamp`/`@UpdateTimestamp` |
| Synthetic seed data | checklist row D | ✅ `V13`, local profile only (`application-local.yml`'s extra `flyway.locations`) |
| `POST /api/v1/customers` | `api-contract.md` §1 | ✅ matches request/response shape, including the Day-3 `eligible` field addition, which is also reflected back into `api-contract.md` |
| KYC simulation endpoint | LLD §2, `api-contract.md` §1a | ✅ matches — correctly *not* counted as one of the 8 graded endpoints, correctly left without a role check with that limitation flagged in the study note |

That's a genuinely good match — nothing here was drifted from the docs or forgotten.

## 2. Data model: migrations vs. `data-dictionary.md`

I checked every column, type, nullability, default and constraint for all 13 tables against the data
dictionary. All of them line up — sizes match (`VARCHAR(150)` full_name, `VARCHAR(254)` email, etc.),
`CHECK` constraints match, indexes match (`idx_wallet_customer`, `idx_ledger_wallet_created`, the
partial unique index on `audit_log`, and so on). The `audit_log` → `event_id`/`consumer` merge from the
Day-2 review is correctly implemented as a **partial unique index**
(`WHERE event_id IS NOT NULL`), not a composite primary key — this was flagged in `backlog.md` as
something to get right and it is right.

One thing worth knowing, not a bug: **`V13`'s seed wallets (ids `...021`–`...025`) get their starting
balance from a plain `INSERT ... balance = 1000.00` etc., with no matching `ledger_entry` rows.** That's
fine today (nothing reads ledger entries yet), but when the Phase-5 reconciliation job is built, it will
compare `wallet.balance` against `SUM(ledger_entry)` for every wallet and will immediately flag these
four seed wallets as mismatched, every single time it runs against the local profile. That's not a
production concern (seed data never runs outside `local`), but it's worth either (a) seeding a matching
`TOP_UP` transaction + balanced ledger entries for each non-zero wallet, or (b) explicitly noting in the
reconciliation job's test/README that local seed data is expected to show N pre-existing mismatches.
Flagging now so it doesn't look like a new bug in Phase 5.

## 3. The one real gap: some bad input returns `500`, not the documented `400`

`error-codes.md` is explicit: `400 VALIDATION_FAILED` is for "one or more fields failed Bean Validation"
on *any* POST, and the status-code summary table says `400` means "bad input shape/range" in general.
`GlobalExceptionHandler` currently only has three `@ExceptionHandler`s:

1. `MethodArgumentNotValidException` → `400 VALIDATION_FAILED` (this is what `@Valid` failures throw)
2. `ApiException` (our own domain exceptions) → their own status/code
3. `Exception` (catch-all) → `500 INTERNAL_ERROR`

That list is missing two very common "the client sent something malformed" cases, both of which throw
before `@Valid` ever runs, so they skip handler #1 entirely and fall into the `500` catch-all instead:

- **An invalid enum value in the JSON body.** `KycDecisionRequest` has `@NotNull KycStatus kycStatus`.
  If a caller POSTs `{"kycStatus":"VERIFIED"}` it works; if they POST `{"kycStatus":"BOGUS"}`, Jackson
  throws `HttpMessageNotReadableException` while converting the body — *before* Bean Validation gets a
  chance to run — and that exception isn't `MethodArgumentNotValidException`, so it falls through to the
  catch-all and comes back as `500 INTERNAL_ERROR`. The same thing happens for any malformed JSON body
  (a trailing comma, a string where a number is expected, etc.).
- **A non-UUID path variable.** `CustomerController.decideKyc` takes `@PathVariable UUID customerId`.
  `POST /api/v1/customers/not-a-uuid/kyc-decision` throws `MethodArgumentTypeMismatchException`, which is
  also not caught by name — also `500`.

Neither of these is hard to hit by accident (a typo'd enum value, a copy-pasted non-UUID id in Postman),
and `500` is exactly the response the error contract says should be reserved for "unexpected/unmapped"
failures — a client mistake like this is very much "expected" and should be a `400`.

**Recommendation (not applied):** add two more `@ExceptionHandler`s to `GlobalExceptionHandler` —
`HttpMessageNotReadableException` and `MethodArgumentTypeMismatchException` — both mapped to
`400 VALIDATION_FAILED` (or a new, equally simple `errorCode` like `MALFORMED_REQUEST`, if a sharper
distinction from a Bean Validation failure is wanted later). This is a small, additive change — happy to
make it once confirmed, but holding off since the instruction for this review was report-only.

## 4. Smaller observations (not blocking, worth knowing)

- **`Customer`'s `@Column(unique = true)` on `email`/`phone` is inert.** Because `ddl-auto: validate`
  never generates DDL, that attribute has no effect — the real uniqueness guarantee is entirely
  `V1__create_customer.sql`'s `UNIQUE` constraints plus the service-level `existsByEmail`/`existsByPhone`
  check. Not wrong, just slightly misleading to a future reader who might assume the annotation is doing
  something. No action needed, just worth knowing when asked to "explain every major class."
- **The `Location` header on `POST /api/v1/customers`** points at `/api/v1/customers/{id}`, but there is
  no `GET /api/v1/customers/{id}` endpoint yet (and it isn't one of the 8 graded endpoints in
  `api-contract.md`, so this may never need to exist). A reviewer who follows the Location header would
  get a 404. Purely cosmetic — the REST convention is still the right one to follow, it's just unreachable
  for now.
- **`decidedBy` hardcoded to `"ops-simulation"`** in the controller — already flagged in `D03-01` §9 as a
  known placeholder until Day 6's JWT subject exists. Confirmed still accurate, no new issue.
- **No test yet for `GlobalExceptionHandler.handleUnexpected`** (the generic 500 path) — also already
  flagged in `D03-01` §9. Still true, and now there's a second, more concrete reason to add one: a test
  that posts a bad enum value would have caught the gap in §3 directly. Worth adding both a "genuinely
  unexpected" 500 test and a "malformed enum/UUID" test once the handlers above exist.

## 5. Checklist cross-reference (`06-rules-checklist.md`)

Every row the checklist marks ☑ for Day 3 is genuinely done (Java/Spring/Maven/Postgres/JUnit/Mockito,
Flyway for every change, layered architecture/DTOs, `@RestControllerAdvice` error body, audit columns,
seed data, `POST /api/v1/customers`). Every row it marks ☐ for this phase (wallets, transfers, limits,
Kafka, Redis, JWT/RBAC, idempotency) is genuinely not started — I didn't find any half-built code for
those areas, which is the right amount of restraint for a 13-day-old project following its own plan. The
checklist itself looks accurately maintained; I'm not recommending any change to it.

## 6. Test results

```
CustomerServiceTest:    5 tests run, 0 failures, 0 errors
CustomerControllerTest: 4 tests run, 0 failures, 0 errors
```
Both suites are green as of the last `mvn test` run in `target/surefire-reports/`. They cover: happy-path
creation, blank-field validation, duplicate-email conflict, KYC decision happy path (service layer), and
duplicate-phone / customer-not-found (service layer). They do **not** cover the malformed-enum or
non-UUID-path cases from §3 — which is exactly why that gap wasn't caught by the existing suite.

## 7. Summary for a reviewer skimming this

- Nothing in the Day-3 code contradicts the business requirements, the HLD/LLD, the API contract, the
  error catalogue, or the data dictionary.
- One real, fixable gap: malformed JSON / bad enum / non-UUID path params return `500` instead of `400`.
- One forward-looking note: seed-data balances have no backing ledger entries, which will show up as
  "expected" reconciliation mismatches once that job exists (Phase 5) — not a Day-3 problem.
- Everything else "missing" is explicitly out of scope for Day 3 and tracked correctly in the checklist.
