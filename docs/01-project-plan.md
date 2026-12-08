# 01 · Project Plan (2-week sprint)

You want to finish in 1–2 weeks. This plan squeezes the assignment's 8-week timeline (section 7) into
**14 working days** without dropping any graded item. Each "phase" below is one of the original 8 weeks,
so the order and the exit evidence stay exactly as the document wants them.

## Be honest with yourself about the pace
- 14 days means roughly **8–10 focused hours a day**. The assignment expects 8 weeks; we're compressing
  the *building*, not the *understanding*.
- The rubric fails you for code you can't explain, no matter how fast it was written. So the
  "explain back" step is never skipped. If a day overruns, we push the plan by a day; we don't skip
  correctness, security or explanation.
- A realistic finish is **14–18 days**. That's still very fast.

## How every working session runs

1. **Pick one slice** from today's list.
2. **Explain first:** I explain the concept; you say it back in your own words.
3. **Build the slice** through every layer: migration → entity → repository → service → controller → DTOs → tests.
4. **Run it:** tests green + call the endpoint in Postman.
5. **Explain back:** you explain the code to me as if I were the reviewer. If you can't, we revisit.
6. **Study note** in `docs/study/` (named `Dxx-NN-short-name.md`) + one line in `ai-usage-log.md`.
7. **Commit and push** to GitHub (after you give the go-ahead for git setup).

```mermaid
flowchart LR
    A[Pick slice] --> B[Learn concept] --> C[Build all layers] --> D[Test + Postman]
    D --> E[You explain it back] --> F[Study note + AI log] --> G[Commit + push]
    E -- "can't explain yet" --> B
```

## Overview

```mermaid
gantt
    title Digital Wallet backend — 14-day sprint
    dateFormat  X
    axisFormat  Day %s
    section Design
    Phase 1 Design pack            :d1, 0, 2
    section Build
    Phase 2 Core Java/Spring       :d2, 2, 5
    Phase 3 Security + correctness :d3, 5, 7
    Phase 4 Kafka + Redis          :d4, 7, 9
    Phase 5 Resilience + recon     :d5, 9, 10
    section Prove
    Phase 6 Quality + performance  :d6, 10, 11
    Phase 7 AWS + CI/CD            :d7, 11, 13
    Phase 8 Hardening + demo       :d8, 13, 14
```

---

## Day 1–2 · Phase 1: Design (no code)

| Day | Task | Output file |
|-----|------|-------------|
| 1 | Verify prerequisites; git setup + first push (with your go-ahead) | `03-prerequisites.md` ticked |
| 1 | Business requirements: actors (Customer, Operations, Admin), user stories, acceptance criteria | `docs/design/business-requirements.md` |
| 1 | High-level design (modules, why a modular monolith) + low-level design (state machine, top-up, reversal, limit and rounding rules) | `docs/design/high-level-design.md`, `low-level-design.md` |
| 1 | ERD (conceptual → logical → physical), normalization notes | `docs/database/erd.md` |
| 2 | Data dictionary, constraints, indexes (with the query each one serves), top-5 SQL, locking per operation | `docs/database/data-dictionary.md`, `queries-and-locking.md` |
| 2 | API contract for all 8 endpoints + error body + error code catalogue | `docs/api/api-contract.md`, `error-codes.md` |
| 2 | Kafka event catalogue (8 events, JSON schemas, keys, retry, DLQ, dedup) + Redis design | `docs/events/event-catalogue.md`, `docs/design/redis-design.md` |
| 2 | **Design review together** against `06-rules-checklist.md`; backlog | `docs/design/backlog.md` |

**Exit:** design pack reviewed by you and me.

## Day 3–5 · Phase 2: Core Java / Spring

### Starting point: Spring Initializr

Good instinct — the standard way to start any Spring Boot project is [start.spring.io](https://start.spring.io),
not an empty folder. It generates the `pom.xml`, the Maven Wrapper and the entry-point class for you, so
you avoid typo-prone boilerplate. On Day 3, generate the project with exactly these settings:

| Field | Value |
|---|---|
| Project | **Maven** |
| Language | **Java** |
| Spring Boot | the latest **4.1.x** stable release |
| Group | `com.walletforge` |
| Artifact | `wallet-backend` |
| Name | `wallet-backend` |
| Package name | `com.walletforge.walletbackend` |
| Packaging | **Jar** |
| Java | **21** |

Dependencies to add (we add Kafka, Security and Resilience4j in later days, not now, so today's build
stays simple and easy to run):
- Spring Web
- Spring Data JPA
- PostgreSQL Driver
- Validation
- Flyway Migration
- Spring Boot Actuator (health endpoint, useful from day one)
- (optional) Spring Boot DevTools — auto-restart on save, convenient but not required

We deliberately **skip Lombok**: writing constructors and using Java records ourselves is more lines,
but every line is something you can explain, which matters more here than typing speed.

Download the zip, unzip it into `/Users/bhargav/Java_Project`, open it in IntelliJ, and that's the
skeleton. From there we add:

| Day | Slices |
|-----|--------|
| 3 | Generate the project as above; `docker-compose.yml` (Postgres, Kafka, Redis, Keycloak); Flyway migrations for all tables; seed data; global error handler; correlation-id filter; OpenAPI (springdoc). Slice: **create customer** (+ KYC simulation). |
| 4 | **Create wallet**, **balance view**, **top-up** (system wallet ↔ customer wallet, balanced entries, `Money` record, BigDecimal rules) |
| 5 | **Transfer (ledger-first, happy path)**, **get transfer**, **transaction history** (pagination, sorting, filtering). Unit tests for all. |

**Exit:** all core APIs work in Postman; migrations build an empty DB; unit tests pass.

## Day 6–7 · Phase 3: Security and data correctness

| Day | Slices |
|-----|--------|
| 6 | Keycloak realm (exported to file) + JWT resource server (signature, issuer, audience, expiry); roles CUSTOMER/OPERATIONS/ADMIN; object-level authorization; security tests for every bad-token case |
| 6 | **Concurrency lab:** 20+ concurrent debits — show the bug, then fix with ordered `SELECT … FOR UPDATE` + `CHECK (balance >= 0)` |
| 7 | **Idempotency lab:** `Idempotency-Key` with request hash, stored response, 409 in-progress, 422 different body, concurrent duplicates |
| 7 | **Daily limits** (atomic conditional upsert), **reversal**, audit log, "failure after debit before credit" rollback drill |

**Exit:** security tests, concurrency test, rollback demo.

## Day 8–9 · Phase 4: Kafka and Redis

| Day | Slices |
|-----|--------|
| 8 | Show the dual-write problem; **transactional outbox** + publisher; publish all 8 events with correlation id |
| 8 | **Notification consumer** + inbox dedup; retry + **dead-letter topic**; duplicate event and restart/offset demos |
| 9 | **Redis cache-aside** for balance (TTL, evict on write, Redis-down fallback); Redis rate limit on transfers; Kafka + Redis tests (Testcontainers) |

**Exit:** end-to-end event flow, duplicate/failure/replay demo, cache tests.

## Day 10 · Phase 5: Resilience and reconciliation

- Simulated funding provider (configurable delay/errors) behind an interface.
- Resilience4j timeout, retry (backoff + jitter), circuit breaker, bulkhead; `PENDING` fallback + recovery job.
- **Reconciliation job** (balance vs ledger, balanced transactions) + `reconciliation_result`.

**Exit:** failure simulation results + integration tests.

## Day 11 · Phase 6: Quality and performance

- Fill test gaps; JaCoCo coverage; dependency scan; fix/document findings.
- Seed big synthetic data; **2× EXPLAIN ANALYZE** tuning; find and fix an **N+1**.
- k6 load test on 3 APIs (p50/p95/p99, errors, CPU, heap, DB pool); Hikari pool sizing.
- JVM lab: heap dump, thread dump, GC log; virtual vs platform threads note.

**Exit:** test reports, performance baseline, tuning notes.

## Day 12–13 · Phase 7: AWS and CI/CD

- **Billing alarm first.** Dockerfile; GitHub Actions (build, test, scan, image, deploy).
- Terraform: VPC, security groups, IAM, ECS Fargate, RDS, ElastiCache (or local), Secrets Manager; MSK only
  if available, else local Kafka + documented architecture.
- CloudWatch logs/metrics/alarms, rolling deploy + rollback, backward-compatible migration.
- GitHub Actions authenticates to AWS with **OIDC** (no stored keys). The repo is public, so an AWS key
  in it would be found and abused within minutes.
- `terraform destroy` at the end of each session to avoid charges.

**Exit:** deployment evidence, pipeline run, infra code, rollback plan.

## Day 14 · Phase 8: Hardening and demo

- Runbooks + **3 incident simulations with RCAs**; README + known limitations; finish AI log.
- Final pass on `06-rules-checklist.md`.
- Rehearse the **16 demo questions** out loud; record the demo.

**Exit:** release tag + signed-off deliverables.

---

## Daily rhythm

| When | What |
|------|------|
| Start of day | Re-read today's section + matching rows in `06-rules-checklist.md` |
| Each slice | Build → test → explain back → study note → commit |
| End of day | `docs/study/Dxx-00-day-summary.md`: what I learned, what's still unclear (the "confusion list") |

## If a day overruns
Move the remaining slices to the next day and push the end date. Never trim locking, idempotency,
ledger balance, security or explanation; those are "critical failures" in the rubric. Trim polish
instead (fewer Postman examples, simpler dashboards).
