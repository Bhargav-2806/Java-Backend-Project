# 06 · Rules and Deliverables Checklist

Every requirement from *Java_Backend_Deep_Dive_7_Individual_Project_Assignments.docx* that applies to
project 3.1, as tick boxes. The **Wk** column is the *phase* (1–8) in `01-project-plan.md`; phase N = the assignment's week N, now done in days. At the start of each
phase, read the rows for that phase; at the end, tick what's done and link the evidence.

Legend: ☐ not done · ◐ in progress · ☑ done (add a link to the evidence)

## A. Ground rules (section 1) — always on

| ✔ | Rule |
|---|------|
| ☑ | Java 17 or 21 + Spring Boot; can explain Java 8/11 compatibility differences — `pom.xml` (Java 21, Spring Boot 4.1.3) |
| ☑ | Maven or Gradle, PostgreSQL, JUnit 5, Mockito — `pom.xml`; `CustomerServiceTest`/`CustomerControllerTest` |
| ◐ | Spring MVC, Spring Data JPA, Hibernate, Spring Security, Bean Validation — MVC/JPA/Hibernate/Validation in use since Day 3; Spring Security is Day 6 |
| ☐ | Kafka for domain events; Redis for a *justified* cache/short-lived use |
| ☐ | OAuth2/JWT validation, RBAC, idempotency, transaction boundaries, resilience |
| ☑ | Flyway for **every** schema change — `src/main/resources/db/migration/V1`–`V13` |
| ☐ | Backend API only; no frontend |
| ☐ | No Kubernetes / Helm / Argo CD |
| ☐ | Synthetic data and simulated providers only |
| ☐ | No secrets in code, logs, docs **or AI prompts** |
| ☐ | Each service boundary justified (modular monolith reasoning documented) |
| ☐ | I can explain every major class, query, event, test and decision |

## B. 3.1-specific requirements

| ✔ | Requirement | Wk |
|---|-------------|----|
| ◐ | Modules: Customer, Wallet, Ledger/Transaction, Limit, Notification — each with validation, persistence, authorization, audit, tests — Customer (Day 3), Wallet + a Day-4 slice of Ledger (top-up) + a Day-4 slice of Limit (default row) now exist; authorization is Day 6, Notification is Day 8 | 2–4 |
| ☑ | Tables: customer, wallet, wallet_limit, transfer, transaction, ledger_entry, idempotency_record, outbox_event, notification, audit_log (+ added tables documented) — `src/main/resources/db/migration/V1`–`V12`, `reconciliation_result` in `V12` | 1–2 |
| ☑ | `POST /api/v1/customers` — `CustomerController` | 2 |
| ☑ | `POST /api/v1/wallets` — `WalletController` (Day 4) | 2 |
| ☑ | `POST /api/v1/wallets/balance` — `WalletController` (Day 4; was `GET .../{walletId}/balance`, `walletId` moved into the body by request) | 2 |
| ◐ | `POST /api/v1/wallets/top-ups` — `TopUpController`/`TopUpService` (Day 4; was `.../{walletId}/top-ups`, `walletId` moved into the body by request); always synchronous `201 COMPLETED` so far — no `Idempotency-Key` (Day 7) or simulated-provider `PENDING`/`TOPUP_DECLINED` path (Day 10) yet | 2 |
| ☐ | `POST /api/v1/transfers` | 2 |
| ☐ | `GET /api/v1/transfers/{transferId}` | 2 |
| ☐ | `GET /api/v1/transactions` (paginated, sorted, filtered) | 2 |
| ☐ | `POST /api/v1/transfers/{transferId}/reverse` | 3 |
| ☐ | Each endpoint documented: purpose, role, request/response DTO, validation, status, error codes, idempotency, sample payload | 1 |
| ☐ | Events: WalletCreated, FundsAdded, TransferInitiated, TransferDebited, TransferCredited, TransferCompleted, TransferFailed, TransferReversed — versioned JSON schemas, producer, consumer, key/partition, retry, DLQ, dedup | 1, 4 |
| ☐ | Ledger-first transfer | 2 |
| ☐ | No negative balance under concurrent requests | 3 |
| ☐ | Demo: simultaneous debits | 3 |
| ☐ | Demo: duplicate Idempotency-Key | 3 |
| ☐ | Demo: failure after debit but before credit | 3 |
| ☐ | Demo: duplicate Kafka event | 4 |
| ☐ | Demo: safe reversal | 3 |
| ☐ | Explain locking strategy, transaction boundaries, ledger ↔ balance reconciliation | 3 |
| ☐ | Immutable debit/credit entries sharing a transfer reference | 2 |
| ◐ | Balanced ledger: total debit = total credit per completed transfer — true for top-up's debit/credit pair today (Day 4); transfer itself is Day 5 | 2 |
| ☐ | Idempotency record with request hash + stored response/status | 3 |
| ☐ | Optimistic or pessimistic locking, choice justified | 3 |
| ☐ | Daily limits without race conditions | 3 |
| ☐ | Reconciliation job: wallet balance vs ledger-derived balance | 5 |
| ◐ | APIs return authoritative state; never "success" before both ledger sides commit — true for top-up (Day 4); transfer is Day 5 | 2 |
| ☑ | BigDecimal with explicit currency scale and rounding — `shared.money.Money` (Day 4), docs/design/low-level-design.md §1 | 2 |

## C. Acceptance criteria (3.1 I)

| ✔ | Criterion |
|---|-----------|
| ☐ | Reviewer can run the whole journey in Postman/cURL without editing DB rows |
| ☐ | All endpoints implemented, secured, documented |
| ☐ | Critical ops have transaction boundaries, idempotency, concurrency protection |
| ☐ | Migrations run on an empty DB **and** upgrade an existing DB |
| ☐ | Kafka flow, duplicate handling, failure recovery demonstrated |
| ☐ | Redis use case, keys, TTL, invalidation documented and tested |
| ☐ | Unit, integration, security, API tests pass |
| ☐ | ≥1 performance test and 2 query-tuning exercises |
| ☐ | Logs, metrics, correlation IDs, operational runbook |

## D. Common engineering standards (section 2)

| ✔ | Item | Wk |
|---|------|----|
| ☐ | Java depth shown in project code: OOP/SOLID, collections, generics, streams, exceptions, concurrency, JVM, records/sealed/pattern matching/switch/virtual threads, java.time + BigDecimal, Jackson | 2–6 |
| ☑ | Layered architecture, thin controllers, DTOs (no entities in APIs), constructor injection | 2 |
| ☐ | Validated `@ConfigurationProperties`; profiles only for environment config | 2 |
| ☑ | `@RestControllerAdvice` with error body: timestamp, errorCode, message, path, correlationId, fieldErrors — `GlobalExceptionHandler` | 2 |
| ☐ | Transaction propagation/isolation/rollback explained | 3 |
| ◐ | Versioned API, correct methods/status codes, pagination/sorting/filtering — `/api/v1` + 201/400/404/409 in use; pagination is Day 5 | 2 |
| ◐ | Correlation ID propagated through HTTP and Kafka — `CorrelationIdFilter` (HTTP only so far; Kafka is Day 8) | 2, 4 |
| ☐ | API timeout behaviour defined; no stack traces leaked | 2 |
| ◐ | OpenAPI/Swagger + Postman collection — springdoc wired (`/swagger-ui.html`); Postman collection not started | 2 |
| ☐ | ERD + data dictionary + constraints + indexes (with query and trade-off) + normalization notes | 1 |
| ☐ | Top-5 sample SQL; query patterns for create/update/lookup/history/reporting/reconciliation | 1 |
| ☑ | Audit columns + audit/history strategy — `created_at/updated_at/created_by/updated_by` on `customer`; `audit_log` table (`V11`) | 1–3 |
| ☐ | JPA mappings explained (fetch, cascade, orphan removal, owning side) | 2 |
| ☐ | N+1 found and fixed | 6 |
| ☐ | Race condition demonstrated and fixed | 3 |
| ☐ | 2× EXPLAIN ANALYZE documented | 6 |
| ☐ | Connection pool sizing + exhaustion symptoms | 6 |
| ☑ | Synthetic seed data; repeatable local DB — `db/migration/seed/V13__seed_local_data.sql`, local profile only | 2 |
| ☐ | Backup/restore and data-retention notes | 1, 8 |
| ☐ | Event envelope: eventId, eventType, aggregateId, eventTime, schemaVersion, correlationId | 4 |
| ☐ | Meaningful keys, partitioning/ordering explained | 4 |
| ☐ | Inbox/dedup; bounded retries + DLT; poison messages explained | 4 |
| ☐ | At-least-once vs exactly-once explained | 4 |
| ☐ | Consumer restart / reprocessing / offsets demonstrated | 4 |
| ☐ | Payload minimization + retention defined | 4 |
| ☐ | Redis: reason, source of truth, cache-aside, TTL, keys, invalidation, stampede/hot keys/outage explained; never the ledger | 4 |
| ☐ | JWT: signature, issuer, audience, expiry validated | 3 |
| ☐ | Roles + object-level authorization | 3 |
| ☐ | Least-privilege DB user; secrets in env / Secrets Manager | 3, 7 |
| ☐ | Input validation, payload size limit, no sensitive data in logs | 3 |
| ☐ | Dependency/security scan with findings remediated or documented | 6 |
| ☐ | Resilience: timeout, retry (backoff + jitter), circuit breaker, bulkhead, idempotency, DLQ, safe fallback, compensation | 5 |
| ☐ | Tests: unit, repository, integration, security, Kafka, resilience, concurrency, performance | 2–6 |

## E. Cross-project labs (section 4)

| ✔ | Lab | Wk |
|---|-----|----|
| ☐ | 4.1 ≥20 concurrent requests on one wallet; show wrong result, fix, trade-offs, rollback, why DB Tx can't include HTTP/Kafka | 3 |
| ☐ | 4.2 Idempotency: persist key/hash/status/result; replay; reject different body; expiry; in-progress; concurrent duplicates | 3 |
| ☐ | 4.3 Outbox/inbox: show dual-write problem; outbox in same Tx; safe publisher; inbox dedup; crash/restart | 4 |
| ☐ | 4.4 Security: valid/expired/malformed/wrong-issuer/wrong-audience JWT; other user's resource; role boundaries; rate limiting; log review | 3–4 |
| ☐ | 4.5 Performance/JVM: 3 APIs baseline (throughput, p50/95/99, errors, CPU, heap, DB conns); slow query fix; app bottleneck; heap/thread/GC; virtual threads | 6 |

## F. AWS, CI/CD, operations (sections 5–6)

| ✔ | Item | Wk |
|---|------|----|
| ☐ | Deploy on ECS/Fargate or EC2 (health checks, scaling) — training account only | 7 |
| ☐ | RDS (or documented local equivalent), ElastiCache or local Redis, MSK or local Kafka + documented architecture | 7 |
| ☐ | VPC/subnets/security groups/ALB explained | 7 |
| ☐ | IAM roles, Secrets Manager, KMS, least privilege | 7 |
| ☐ | CloudWatch logs/metrics/alarms; tracing explained | 7 |
| ☐ | Terraform for selected infra | 7 |
| ☐ | GitHub Actions: build, test, static analysis, dependency scan, package, deploy | 7 |
| ☐ | Rolling or blue-green release + rollback | 7 |
| ☐ | Backward-compatible Flyway migration in a release | 7 |
| ☐ | Incident evidence: slow API, error rate, memory, thread starvation, pool exhaustion, Kafka lag, Redis outage, provider outage, bad release | 8 |
| ☐ | Ops docs: README, architecture, API + Postman, ERD + migration + tuning, Kafka catalogue + DLQ replay, Redis design, security notes, deployment + rollback checklist, dashboards/alerts, ≥3 runbooks + RCAs | 8 |

## G. Final deliverables (section 8) — 21 items

| ✔ | Deliverable | Where it will live |
|---|-------------|--------------------|
| ☐ | 1. Business requirement doc (user stories + acceptance criteria) | `docs/design/business-requirements.md` |
| ☐ | 2. HLD and LLD | `docs/design/` |
| ☐ | 3. Component and sequence diagrams | `docs/05-…`, `docs/design/` |
| ☐ | 4. Full DB design pack + all migrations | `docs/database/`, `src/main/resources/db/migration/` |
| ☐ | 5. Source code | `src/` |
| ☐ | 6. REST API spec + Postman collection | `docs/api/`, `postman/` |
| ☐ | 7. Kafka schemas + producer/consumer | `docs/events/`, code |
| ☐ | 8. Redis design + implementation | `docs/design/redis-design.md` |
| ☐ | 9. OAuth2/JWT + authorization | `shared/security/` |
| ☐ | 10. Idempotency, concurrency, transaction design note | `docs/design/correctness.md` |
| ☐ | 11. Unit/integration/API/security test reports | `docs/testing/` |
| ☐ | 12. Performance results + SQL tuning evidence | `docs/testing/`, `docs/database/` |
| ☐ | 13. JVM notes (heap, thread, GC) | `docs/jvm/` |
| ◐ | 14. Dockerfile / local dependency setup — `docker-compose.yml` done Day 3; `Dockerfile` itself is Day 12–13 | root |
| ☐ | 15. Terraform + AWS evidence | `infra/terraform/` |
| ☐ | 16. CI/CD pipeline + run evidence | `.github/workflows/` |
| ☐ | 17. CloudWatch (or local) monitoring evidence | `docs/ops/` |
| ☐ | 18. Release and rollback checklist | `docs/ops/` |
| ☐ | 19. 3 incident simulations + RCAs | `docs/ops/` |
| ☐ | 20. AI usage log | `docs/ai-usage-log.md` |
| ☐ | 21. README, known limitations, demo recording or sign-off | root |

## H. Demo rehearsal (section 10) — practise each out loud

☐ 1 business workflow & boundaries · ☐ 2 one API from validation to commit · ☐ 3 key invariant & how
code + DB enforce it · ☐ 4 concurrency demo · ☐ 5 propagation/isolation · ☐ 6 JWT + object-level auth
failure · ☐ 7 Kafka contract/key/retry/DLQ/dedup · ☐ 8 outbox/inbox · ☐ 9 Redis keys/TTL/outage ·
☐ 10 provider timeout & retry choice · ☐ 11 query plan · ☐ 12 OOM / thread starvation / pool exhaustion
investigation · ☐ 13 tests & failure modes · ☐ 14 p95/p99 · ☐ 15 AWS/IAM/secrets/CI-CD/rollback ·
☐ 16 one RCA

## I. Pass standard

70/100 overall **and no critical failure** in security, data integrity/idempotency, or ability to
explain the code. Rubric weights: Java/JVM 15 · Spring/architecture 15 · DB/Hibernate 15 · Security 10 ·
Kafka/Redis 15 · Resilience 10 · Testing/performance 10 · AWS/CI-CD/ops 7 · Docs/AI discipline 3.
