# High-Level Design (HLD)

## Digital Wallet and Fund Transfer Backend

**Day:** 1 · Read after `business-requirements.md`. The system diagram, module diagram and ERD live in
[`../05-architecture-and-diagrams.md`](../05-architecture-and-diagrams.md) — this file explains the
*decisions* behind them.

---

## 1. Architecture style: modular monolith

**Decision:** one Spring Boot application containing five modules (`customer`, `wallet`, `ledger`,
`limit`, `notification`), not five separate services.

**Why:** the assignment explicitly warns against adding microservices just to increase the count, and
asks us to justify every boundary. A transfer must update the wallet balance, consume the daily limit and
record ledger entries **in one database transaction** — if those lived in separate services, we'd need a
distributed transaction (saga) for no real benefit, since they share the same consistency requirement and
the same data store. Keeping them in one deployable unit, with real module boundaries enforced by package
structure (and later an ArchUnit test), gives us the engineering discipline of microservices without the
operational cost.

**Why `notification` could become its own service, but doesn't need to yet:** it only *reacts* to Kafka
events; it never needs to join a transaction with the others. If it ever required an independent
deployment or scaling profile, it could be extracted with no change to the other modules' code — that's
the proof the boundary is real.

## 2. Data ownership

| Module | Owns these tables | Reads | Never touches |
|--------|--------------------|-------|----------------|
| customer | `customer` | — | wallet/ledger internals |
| wallet | `wallet` | `customer` (existence/status check) | ledger internals |
| ledger | `transaction`, `ledger_entry`, `transfer`, `idempotency_record`, `outbox_event`, `reconciliation_result` | `wallet` (lock + update), `limit` (consume) | — |
| limit | `wallet_limit`, `daily_limit_usage` | `wallet` (existence check) | ledger internals |
| notification | `notification` (plus dedup rows it writes into the shared `audit_log`) | nothing synchronously — only Kafka events | every other table |
| shared (cross-cutting) | `audit_log` | — | — |

A module exposes a small `application` service interface; every cross-module call goes through that
interface, never through another module's repository or entity.

## 3. Synchronous vs asynchronous boundaries

- **Synchronous (REST → DB, same transaction):** customer creation, wallet creation, balance read,
  top-up ledger write, transfer ledger write, reversal, limit consumption. These must be strongly
  consistent, so they are not allowed to go through Kafka.
- **Asynchronous (via Kafka, eventually consistent):** notifications. A notification arriving a few
  seconds late is acceptable; a wallet balance being wrong even briefly is not.
- **Outbox in between:** the transactional outbox pattern bridges the two — the DB write and the
  "intent to publish" are the same transaction; the actual Kafka send happens afterwards, safely.

## 4. Request flow (every API call)

```
Client → [CorrelationIdFilter] → [JWT auth + role check] → Controller (validate DTO)
       → Application service (@Transactional, object-level auth check)
       → Domain rules (entities enforce invariants) → Repository (JPA/Hibernate) → PostgreSQL
       ← DTO mapped from result ← Controller
       ← JSON response (or RestControllerAdvice error body on failure)
```

Every response — success or error — carries the same `correlationId` the request arrived with (or a
generated one), so a support engineer can trace one customer action across logs, the database and Kafka.

## 5. Why PostgreSQL as the only source of truth

The ledger is financial data: it must survive a crash, be queryable with real transactions, and support
row-level locking (`SELECT … FOR UPDATE`) and check constraints (`balance >= 0`). Redis is explicitly
**not** allowed to be the record of a financial ledger (assignment rule, section 2.6) — we only cache
*derived, rebuildable* data there (the balance view, rate-limit counters).

## 6. Consistency model

| Operation | Consistency need | Mechanism |
|-----------|------------------|-----------|
| Debit + credit in one transfer | Must both happen or neither | Single DB transaction, both writes inside it |
| Concurrent transfers on the same wallet | No lost updates, no negative balance | Pessimistic row lock (`SELECT … FOR UPDATE`), wallets locked in a fixed order (lowest id first) to avoid deadlocks, plus a DB `CHECK (balance >= 0)` as a last line of defence |
| Daily limit under concurrency | Never jointly exceeded | Atomic conditional `UPDATE … WHERE used + :amt <= daily_limit` in the same transaction as the debit |
| Duplicate request (client retry, double-click, network retry) | Exactly-once business effect | `Idempotency-Key` + stored request hash + stored response |
| DB commit vs Kafka publish | No event lost, no event "phantom" published without the DB change | Transactional outbox (write together) + separate publisher process |
| Duplicate Kafka delivery | No duplicate business effect (e.g. two notifications) | Inbox dedup row in `audit_log` (`event_id` + `consumer`, partial unique index — merged from the old standalone `processed_event` table on Day-2 review), checked in the same transaction as the consumer's own write |
| Balance vs ledger drift | Caught, not silently wrong | Scheduled reconciliation job comparing `wallet.balance` to `SUM(ledger_entry)` |

## 7. Technology choices and why

| Concern | Choice | Why |
|---------|--------|-----|
| Language/runtime | Java 21 | LTS; virtual threads, records, sealed types, pattern-matching switch — all demonstrable in the rubric |
| Framework | Spring Boot 4.1.x | Required by the assignment; mature ecosystem for JPA, Security, Kafka, Redis |
| Build | Maven (wrapper) | Simpler XML model for a beginner; pinned version via `./mvnw` |
| Database | PostgreSQL 16 | Required; strong transactional guarantees, `FOR UPDATE`, `EXPLAIN ANALYZE` |
| Migrations | Flyway | Required; simple SQL-first migrations, easy to read and explain |
| Messaging | Apache Kafka | Required; ordered, partitioned, durable event log fits domain events |
| Cache | Redis | Required (justified use only): balance-view cache-aside, rate limiting |
| Identity | Keycloak (Docker) | Real OAuth2/OIDC issuer; see `D00-01-currency-and-login-decisions.md` |
| Resilience | Resilience4j | Industry-standard timeout/retry/circuit-breaker/bulkhead library for Spring |
| Testing | JUnit 5, Mockito, Testcontainers | Required; Testcontainers gives real Postgres/Kafka/Redis in integration tests, not mocks |
| API docs | springdoc-openapi (Swagger UI) | Auto-generates OpenAPI from annotated controllers |
| Local infra | Docker Compose | One command (`docker compose up`) starts Postgres, Kafka, Redis, Keycloak |
| CI/CD | GitHub Actions | Required option; free for a public repo |
| Cloud | AWS (ECS/Fargate, RDS, ElastiCache, Secrets Manager, Terraform) | Bhargav has an AWS account ready; no Kubernetes per the assignment |

## 8. Non-functional requirements, made concrete

| NFR | Concrete target for this project |
|-----|-----------------------------------|
| Correctness | Zero negative balances under test load; zero unbalanced completed transfers |
| Security | 100% of state-changing endpoints require a valid JWT + correct role + object-level check |
| Latency (local load test) | p95 < 300 ms, p99 < 800 ms for balance/transfer under the week-6 load test, as a learning baseline, not a production SLA |
| Availability of the demo | Runs fully offline via Docker Compose; AWS deployment is an additional, separate demonstration |
| Idempotency | Every unsafe POST (`top-ups`, `transfers`, `reverse`) requires `Idempotency-Key` |
| Observability | Every log line includes `correlationId`; every event includes `eventId`, `correlationId` |

## 9. Risks and mitigations

| Risk | Mitigation |
|------|-----------|
| Running out of time in a 14-day sprint | Plan trims polish, never correctness/security (see `01-project-plan.md`) |
| Keycloak setup taking too long | Fallback to a simple token simulator (same Spring Security config) |
| AWS costs | Billing alarm before any resource is created; `terraform destroy` after each session |
| Public repo leaking a secret | `.gitignore` + `.env.example` only + GitHub Actions OIDC (no stored AWS keys) + pre-commit reminder |
| Learning curve on Kafka/locking/Resilience4j | Each is introduced with a dedicated "explain first" step and a study note before coding |

## 10. Decisions confirmed on 8 Dec 2026

- **Package name:** `com.walletforge.walletbackend` — a neutral name, not tied to Bhargav's own name.
  This is also the Group Id you enter in Spring Initializr (Day 3).
- **Business-day timezone for daily limits:** "Asia time" confirmed — pending one choice between
  `Asia/Manila` (matches the GCash client context the assignment describes) and `Asia/Kolkata` (matches
  where Bhargav is actually testing from). Using `Asia/Kolkata` for now since it's simplest to test
  against local time; easy to change to `Asia/Manila` later since it's one `ZoneId` constant.
