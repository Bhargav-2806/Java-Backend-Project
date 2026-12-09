# D03-01 · Project foundation + customer creation/KYC slice

**Date:** 2026-12-09 · **Day:** 3 · **Checklist items covered:** `06-rules-checklist.md` rows —
Java/Spring Boot/Maven/Postgres/JUnit5/Mockito (A), Flyway for every schema change (A), tables +
`POST /api/v1/customers` (B), layered architecture/DTOs/constructor injection (D),
`@RestControllerAdvice` error body (D), correlation id (D, HTTP half), OpenAPI (D, springdoc half),
audit columns (D), synthetic seed data (D).

## 1. What we built

The runnable Spring Boot skeleton (Maven project, `docker-compose.yml` for Postgres/Kafka/Redis/
Keycloak, all 12 Flyway migrations, a cross-cutting error handler and correlation-id filter, OpenAPI
docs) plus the first real vertical slice: register a customer and simulate a KYC decision, end to
end from HTTP request to a Postgres row and back.

## 2. Concepts in plain words

- **Spring Initializr / `pom.xml`:** a `pom.xml` just lists "which library jars this project needs"
  and "which Java version to compile for". Maven reads it and does the actual downloading/compiling.
  We generated ours from the real start.spring.io (through a browser, since this sandbox can't reach
  the internet directly) with exactly the dependencies Day 3 needs — nothing from later days yet.
- **Flyway migration:** a plain `.sql` file, numbered `V1`, `V2`, ... Flyway keeps a table
  (`flyway_schema_history`) of which numbers have already run, and runs any new ones, in order, once.
  You never edit a migration that has already run against a real database — you write a new one that
  changes things further. This is *why* the schema is reproducible: anyone who runs all the `V` files
  in order gets the exact same database, which is what "migrations run on an empty DB" (acceptance
  criterion) means.
- **`@RestControllerAdvice`:** one class that every controller's exceptions get routed through, so
  the JSON error shape (`timestamp`/`errorCode`/`message`/`path`/`correlationId`/`fieldErrors`) is
  written in exactly one place instead of copy-pasted into every controller.
- **Correlation id + MDC:** `MDC` (Mapped Diagnostic Context) is a per-request, per-thread map that
  the logging library reads automatically. We put the correlation id in there once, at the very start
  of the request (`CorrelationIdFilter`), and every log line for that request — from any class —
  can include it without that class having to know about it.
- **JPA optimistic locking (`@Version`):** `customer.version` isn't something we set — Hibernate reads
  it, and on `UPDATE` adds `WHERE version = <value it read>` and bumps it by one. If two requests
  loaded the same row and both try to update it, the second one's `UPDATE` matches zero rows and
  Hibernate throws `OptimisticLockException` instead of silently overwriting the first change. We
  don't need this for anything in the customer slice yet (nothing concurrent touches one customer
  row), but the column exists in the schema, so the entity maps it correctly from day one.
- **`@WebMvcTest` vs a full `@SpringBootTest`:** `@WebMvcTest(CustomerController.class)` starts only
  the web layer (that one controller + the global advice + servlet filters) with the service layer
  replaced by a Mockito mock (`@MockitoBean` — Spring Boot 4 removed the older `@MockBean`). No
  database, no Flyway, no Docker needed to run it. That's deliberate: it should be possible to prove
  "validation and status codes are correct" before Postgres is even running.

## 3. How it flows

```mermaid
sequenceDiagram
    participant Client
    participant Filter as CorrelationIdFilter
    participant Controller as CustomerController
    participant Service as CustomerService
    participant Repo as CustomerRepository
    participant DB as Postgres (customer table)

    Client->>Filter: POST /api/v1/customers {fullName, email, phone}
    Filter->>Filter: MDC.put("correlationId", ...)
    Filter->>Controller: forward request
    Controller->>Controller: @Valid validates the body
    Controller->>Service: createCustomer(fullName, email, phone)
    Service->>Repo: existsByEmail / existsByPhone
    Repo->>DB: SELECT EXISTS (...)
    DB-->>Repo: false, false
    Service->>Repo: save(new Customer(... status=ACTIVE, kyc=PENDING))
    Repo->>DB: INSERT INTO customer (...)
    DB-->>Repo: generated id, created_at, version=0
    Repo-->>Service: saved Customer
    Service-->>Controller: Customer
    Controller-->>Client: 201 Created + CustomerResponse (Location header)
```

## 4. Key code (with why)

**Why `Customer` has no public setters, only `decideKyc(...)`:**
```java
public void decideKyc(KycStatus newStatus, String decidedBy) {
    this.kycStatus = newStatus;
    this.updatedBy = decidedBy;
}
```
If any code anywhere could call `setKycStatus(...)`, there would be no single place to guarantee
"every KYC change also records who changed it". With only this method, that pairing can't be
forgotten — which is the whole point of putting business rules in `domain`, not `api` or
`application` (folder-structure doc).

**Why the uniqueness check is in the service, not left to the database:**
```java
if (customerRepository.existsByEmail(email)) {
    throw new EmailAlreadyExistsException(email);
}
```
The `UNIQUE (email)` constraint in `V1__create_customer.sql` is still there and still the real
guarantee (two concurrent requests with the same email can both pass this `existsByEmail` check and
then one `INSERT` will fail at the database). But without this check, that failure would come back
as a generic `DataIntegrityViolationException`, which `GlobalExceptionHandler`'s `Exception` catch-all
would turn into an unhelpful `500 INTERNAL_ERROR` — not the documented `409 EMAIL_ALREADY_EXISTS`. The
service-level check is what makes the *normal* case return the right error; the constraint is what
makes the *race* case safe either way.

**Why `decideKyc` in the service doesn't call `.save(customer)`:**
```java
Customer customer = customerRepository.findById(customerId)
        .orElseThrow(() -> new CustomerNotFoundException(customerId));
customer.decideKyc(newStatus, decidedBy);
return customer;
```
`findById` inside an `@Transactional` method returns a row Hibernate is already tracking ("managed").
Any field change on it is noticed automatically and written out as an `UPDATE` when the transaction
commits ("dirty checking") — calling `save()` again would be harmless but redundant.

## 5. Database changes

12 new Flyway migrations, `V1` through `V12`, one table each, straight from
`docs/database/data-dictionary.md` (constraints and indexes included) — plus `V13`, a seed-data
migration that only runs on the `local` Spring profile (`application-local.yml` adds
`classpath:db/migration/seed` to `spring.flyway.locations`; the plain `application.yml` used
everywhere else does not). Seed data: 1 system customer + system wallet, 5 synthetic customers with
varied `status`/`kycStatus` so every branch of the eligibility rule has test data, each with a PHP
wallet and default limits.

## 6. How to run and test it

- `docker compose up -d`, then `mvn spring-boot:run -Dspring-boot.run.profiles=local` (see README).
- `mvn test` — runs `CustomerServiceTest` (pure Mockito) and `CustomerControllerTest` (`@WebMvcTest`).
- Postman/cURL: see the README's "Run it locally" section for the two example requests
  (create a customer, then verify their KYC).
- Swagger UI: `http://localhost:8080/swagger-ui.html`.

## 7. What could go wrong (failure cases)

| Case | What the system does | Test that proves it |
|------|----------------------|---------------------|
| Blank/too-short `fullName`, bad email, non-E.164 phone | `400 VALIDATION_FAILED` with `fieldErrors` | `CustomerControllerTest#...whenFullNameIsBlank` |
| Email already registered | `409 EMAIL_ALREADY_EXISTS` | `CustomerServiceTest#...EmailAlreadyExists`, `CustomerControllerTest#...EMAIL_ALREADY_EXISTS` |
| Phone already registered (different customer, same phone) | `409 PHONE_ALREADY_EXISTS` | `CustomerServiceTest#...PhoneAlreadyExists` |
| KYC decision for an id that doesn't exist | `404 CUSTOMER_NOT_FOUND` | `CustomerServiceTest#...CustomerNotFound` |
| Any unmapped exception | `500 INTERNAL_ERROR`, real cause only in the server log, never the response | `GlobalExceptionHandler.handleUnexpected` (not yet covered by a dedicated test — see §9) |

## 8. Reviewer questions I should be able to answer

1. Q: Why does `createCustomer` check `existsByEmail`/`existsByPhone` in Java when the database
   already has unique constraints? — **My answer:** _fill in after reading §4 above and restating it
   without looking._
2. Q: What happens if two requests to create a customer with the same email arrive at the exact same
   moment? — **My answer:** _fill in — trace through both the service check and the constraint._
3. Q: Why is `Customer`'s `id` field assigned by `@GeneratedValue(strategy = GenerationType.UUID)`
   instead of relying on the column's `DEFAULT gen_random_uuid()`? — **My answer:** _fill in._
4. Q: What does `@WebMvcTest` start, and what does it deliberately not start? — **My answer:** _fill
   in._

## 9. Still confusing / to revisit

- No test yet directly exercises `GlobalExceptionHandler.handleUnexpected` (the generic 500 path) —
  worth adding once there's a convenient way to force an unexpected exception in a slice test.
- `decideKyc`'s `decidedBy` is hardcoded to `"ops-simulation"` in the controller until Day 6 wires up
  a real JWT subject — flagged so it isn't mistaken for the real actor later.
- `GenerationType.UUID` (Hibernate assigns the id in Java) vs the column's own `DEFAULT
  gen_random_uuid()` (Postgres would assign it): we rely on the first and the second is effectively
  unused right now. Worth being able to explain why that's fine (the column default is still useful
  as a safety net for anything that inserts outside JPA, like the seed migration, which sets ids
  explicitly instead either way).

## 10. AI usage for this task

Claude (this session) generated the Maven project via a browser pane against the real
start.spring.io (this sandbox has no direct internet access), looked up current library versions
that matter for correctness (Spring Boot 4.1.3, springdoc 3.2.1, the Kafka KRaft docker-compose
pattern, the `@MockBean` → `@MockitoBean` rename in Spring Boot 4) via web search rather than
training memory, and wrote all the files listed in this note's §4–§6. Also copied into
`docs/ai-usage-log.md`.
