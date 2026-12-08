# 01 · Project Plan (8 weeks)

This plan follows section 7 of the assignment ("Eight-week backend execution plan") week for week. Each
week lists **what we build**, **the vertical slices**, the **study notes** it produces and the **exit
evidence** the assignment demands. A week is "done" only when its exit evidence exists.

## How every working session runs

1. **Pick one slice** from the week (small enough to finish in 1–3 sessions).
2. **Explain first:** I explain the concept in plain words; you say it back in your own words.
3. **Build the slice** through every layer: migration → entity → repository → service → controller → DTOs → tests.
4. **Run it:** tests green + hit the endpoint in Postman.
5. **Explain back:** you explain the code to me as if I were the reviewer. Anything you can't explain, we revisit.
6. **Write the study note** in `docs/study/` and update `ai-usage-log.md`.
7. **Commit** with a clear message (only after you've approved git setup).

```mermaid
flowchart LR
    A[Pick slice] --> B[Learn concept] --> C[Build all layers] --> D[Test + Postman]
    D --> E[You explain it back] --> F[Study note + AI log] --> G[Commit]
    E -- "can't explain yet" --> B
```

---

## Week 1 · Design (no code)

**Goal:** an approved design pack and a backlog. Reviewers grade this, and every later week depends on it.

| Day | Task | Output file |
|-----|------|-------------|
| 1 | Install & verify prerequisites; create GitHub repo (with your go-ahead) | `03-prerequisites.md` ticked |
| 1 | Business analysis: actors (Customer, Operations, Admin), user stories, acceptance criteria | `docs/design/business-requirements.md` |
| 2 | Domain model and module boundaries; why a modular monolith | `docs/design/high-level-design.md` |
| 2 | Transfer lifecycle (state machine), top-up, reversal, limit rules, rounding rules | `docs/design/low-level-design.md` |
| 3 | Conceptual → logical → physical ERD; normalization (1NF/2NF/3NF) decisions | `docs/database/erd.md` |
| 3–4 | Data dictionary for all 10+ tables; constraints; indexes with the query each supports | `docs/database/data-dictionary.md` |
| 4 | Top-5 SQL queries; transaction boundaries, isolation, locking per critical operation | `docs/database/queries-and-locking.md` |
| 5 | API contract for all 8 endpoints (purpose, role, request/response DTO, validation, status, errors, idempotency, sample) | `docs/api/api-contract.md` |
| 5 | Error body contract (timestamp, errorCode, message, path, correlationId, fieldErrors) + error code catalogue | `docs/api/error-codes.md` |
| 6 | Kafka event catalogue: 8 events, versioned JSON schemas, key, producer, consumer, retry, DLQ, dedup | `docs/events/event-catalogue.md` |
| 6 | Redis design: what we cache and why, keys, TTL, invalidation | `docs/design/redis-design.md` |
| 7 | Sequence diagrams for every flow; backlog for weeks 2–8; review against `06-rules-checklist.md` | `docs/design/backlog.md` |

**Exit evidence:** design pack reviewed (by you, and your lead if there is one) + backlog.

---

## Week 2 · Core Java / Spring

**Goal:** runnable APIs, migrations, unit tests. No security yet (we add it in week 3).

Slices, in order:
1. **Skeleton** — Spring Boot project, Maven wrapper, `docker-compose.yml` with PostgreSQL, Flyway
   baseline migration, health endpoint, global `@RestControllerAdvice` with the error contract,
   correlation-id filter.
2. **Create customer** — `POST /api/v1/customers` (+ KYC status simulation, eligibility rules).
3. **Create wallet** — `POST /api/v1/wallets` (one wallet per customer per currency, unique constraint).
4. **Balance view** — `GET /api/v1/wallets/{walletId}/balance`.
5. **Top-up (simulated)** — `POST /api/v1/wallets/{walletId}/top-ups`: writes a `transaction` + ledger
   entries (credit wallet, debit the system "funding" account) and updates the balance in one transaction.
6. **Transfer (happy path)** — `POST /api/v1/transfers` + `GET /api/v1/transfers/{id}`, ledger-first,
   balanced entries, BigDecimal scale 2 with `RoundingMode.HALF_EVEN`.
7. **Transaction history** — `GET /api/v1/transactions` with pagination, sorting and filtering.

Java depth shown this week: records for DTOs, sealed interface for transfer outcomes, enums + switch
expressions for status, immutability of ledger entries, `BigDecimal` and `java.time`.

**Exit evidence:** APIs run from Postman, migrations build an empty DB, unit tests pass.

---

## Week 3 · Security and data correctness

1. **JWT resource server** (Keycloak or simulator): validate signature, issuer, audience, expiry.
2. **Roles:** `CUSTOMER`, `OPERATIONS`, `ADMIN`; **object-level authorization** (a customer can only see their own wallet).
3. **Concurrency lab (4.1):** a test firing 20+ concurrent debits at one wallet. First show the wrong
   result (lost update / negative balance), then fix it with **pessimistic locking** (`SELECT ... FOR
   UPDATE`, wallets locked in id order) and a DB `CHECK (balance >= 0)` as the last line of defence.
4. **Idempotency lab (4.2):** `Idempotency-Key` header on top-ups and transfers; store key + request
   hash + status + response; same key + same body = original response; same key + different body = 422;
   still processing = 409.
5. **Daily limits without races:** `wallet_limit` usage row updated atomically
   (`UPDATE ... SET used = used + :amt WHERE used + :amt <= daily_limit`) in the same transaction as the debit.
6. **Reversal:** `POST /api/v1/transfers/{id}/reverse` creates *new* opposite ledger entries (never edits old ones).
7. **Audit trail:** `audit_log` rows + `created_by/updated_by` columns.
8. **Failure drill:** "failure after debit but before credit" → whole DB transaction rolls back; transfer ends `FAILED`, never `COMPLETED`.

**Exit evidence:** security tests (valid/expired/malformed/wrong issuer/wrong audience/wrong role/other
user's wallet), concurrency test, rollback demonstration.

---

## Week 4 · Kafka and Redis

1. Kafka + Kafka UI in Docker Compose.
2. **Transactional outbox (4.3):** write `outbox_event` in the same DB transaction as the business change;
   a scheduled publisher sends pending rows and marks them `SENT`. Demonstrate the dual-write problem first.
3. Publish the 8 events: `WalletCreated, FundsAdded, TransferInitiated, TransferDebited, TransferCredited, TransferCompleted, TransferFailed, TransferReversed`. Key = `walletId` (or `transferId` for transfer events) for ordering.
4. **Notification module** consumes events → `notification` records; **inbox table** (`processed_event`) for dedup.
5. Retry with bounded attempts + **dead-letter topic**; replay procedure.
6. Demonstrate duplicate Kafka event (no duplicate notification) and consumer restart/offset behaviour.
7. **Redis cache-aside** for the balance view (or customer profile/limit config): hit, miss, DB fallback,
   TTL, invalidation after every write, behaviour when Redis is down. Postgres stays the source of truth.
8. Optional: Redis-based rate limiting for the transfer endpoint (covers 4.4 abuse protection).

**Exit evidence:** end-to-end event flow, duplicate + failure/replay demo, cache tests.

---

## Week 5 · Integrations and resilience

1. **Simulated external provider** for top-ups (e.g. a fake "bank/card funding provider" with
   configurable latency and error rate) behind an interface (adapter pattern).
2. Resilience4j: **timeout, retry with exponential backoff + jitter (transient errors only), circuit
   breaker (closed/open/half-open), bulkhead**.
3. Safe fallback: top-up becomes `PENDING`/`UNKNOWN`, never a fake success.
4. **Reconciliation job:** scheduled job comparing `wallet.balance` with `SUM(credits) - SUM(debits)`
   from `ledger_entry`; mismatches recorded and alerted. Also checks every completed transfer is balanced.
5. Compensation for multi-step flows (reversal as compensation).

**Exit evidence:** failure simulation results, integration tests with Testcontainers.

---

## Week 6 · Quality and performance

1. Fill test gaps: unit, repository, integration, security, Kafka, resilience, concurrency.
2. Coverage report (JaCoCo), static analysis, dependency scan (OWASP Dependency-Check or Trivy).
3. Seed large synthetic data; **two `EXPLAIN ANALYZE` tuning exercises** (e.g. transaction history, reconciliation sum).
4. Find and fix an **N+1** problem (fetch join / entity graph / projection).
5. Load test 3 APIs (k6 or Gatling): throughput, p50/p95/p99, error rate, CPU, heap, DB pool.
6. JVM lab: take a heap dump, thread dump, GC log; virtual vs platform threads note.
7. Connection pool sizing (HikariCP) and pool-exhaustion experiment.

**Exit evidence:** test reports, performance baseline, tuning notes.

---

## Week 7 · AWS and CI/CD (no Kubernetes)

1. Dockerfile (multi-stage) for the app.
2. **GitHub Actions:** checkout → build → tests → static analysis → dependency scan → image → deploy.
3. **Terraform:** VPC, security groups, IAM roles, ECS Fargate (or EC2), RDS PostgreSQL, ElastiCache
   (or local), Secrets Manager. Kafka: MSK only if available, else local + documented architecture.
4. CloudWatch logs, metrics, alarms; health checks; rolling deploy + rollback demonstration.
5. Backward-compatible Flyway migration during a release.
6. **Cost safety:** billing alarm first, `terraform destroy` after each practice session.

**Exit evidence:** deployment evidence, pipeline run, infrastructure code, rollback plan.

---

## Week 8 · Hardening and review

1. Fix defects; final pass over `06-rules-checklist.md`.
2. Runbooks (Kafka DLQ replay, Redis outage, DB pool exhaustion, provider outage, bad release).
3. **Three incident simulations + RCA documents.**
4. README, known limitations, AI usage log final review.
5. Rehearse all **16 demo questions** (section 10) out loud, twice; record the demo.

**Exit evidence:** release candidate tag + signed-off deliverables.

---

## Weekly rhythm

| When | What |
|------|------|
| Start of week | Re-read this week's section + the matching part of `06-rules-checklist.md` |
| Every session | One slice → explain back → study note → AI log |
| End of week | Check exit evidence exists; write `docs/study/Wx-00-week-summary.md` (what you learned, what's still unclear) |

## If you fall behind

Do not skip a week's *correctness* items (locking, idempotency, ledger balance, security). Those are
"critical failures" in the rubric. Trim polish instead (e.g. fewer Postman examples, simpler Terraform).
