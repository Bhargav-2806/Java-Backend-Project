# 04 · Project Folder Structure

## The idea in one sentence
We organise code **by business module first, then by layer inside each module** ("package by feature"),
so everything about wallets lives in `wallet/`, and you can see the module boundaries the assignment asks
you to explain.

Why not the classic `controller/ service/ repository/` folders at the top? Because with five modules,
each of those folders would hold a mix of unrelated classes, and nothing would stop `notification` code
from reaching straight into `ledger` tables. Package-by-module makes boundaries visible and testable.

## Full layout (target by Day 14)

```text
Java_Project/                          ← git repository root
├── README.md                          ← prerequisites, setup, env vars, run commands
├── pom.xml                            ← Maven build file (dependencies, plugins)
├── mvnw, mvnw.cmd, .mvn/              ← Maven Wrapper: pins the Maven version
├── .gitignore                         ← keeps target/, .idea/, .env out of git
├── .env.example                       ← variable NAMES only, no real secrets
├── docker-compose.yml                 ← local Postgres, Kafka, Kafka UI, Redis, Keycloak
├── Dockerfile                         ← (Day 12–13) packages the app
│
├── src/main/java/com/walletforge/walletbackend/
│   ├── WalletApplication.java         ← Spring Boot entry point
│   │
│   ├── customer/                      ← MODULE: profile, status, KYC simulation, eligibility
│   │   ├── api/                       ←   controller + request/response DTOs (records)
│   │   ├── application/               ←   service classes: use cases, transactions
│   │   ├── domain/                    ←   entities, enums, business rules, domain exceptions
│   │   └── infrastructure/            ←   JPA repositories, adapters
│   │
│   ├── wallet/                        ← MODULE: creation, status, currency, balance view (+ Redis cache)
│   │   └── api/ application/ domain/ infrastructure/
│   │
│   ├── ledger/                        ← MODULE: transfer, transaction, ledger_entry, top-up, reversal,
│   │   │                                         reconciliation job
│   │   └── api/ application/ domain/ infrastructure/
│   │
│   ├── limit/                         ← MODULE: per-transaction + daily limits, consumption, reset
│   │   └── api/ application/ domain/ infrastructure/
│   │
│   ├── notification/                  ← MODULE: Kafka consumer → notification records (inbox dedup)
│   │   └── api/ application/ domain/ infrastructure/
│   │
│   ├── provider/                      ← simulated external funding provider (Day 10, resilience)
│   │
│   └── shared/                        ← cross-cutting code used by all modules
│       ├── error/                     ←   @RestControllerAdvice, ErrorResponse, error codes
│       ├── idempotency/               ←   Idempotency-Key handling, idempotency_record
│       ├── outbox/                    ←   outbox_event writer + scheduled publisher
│       ├── events/                    ←   event envelope (eventId, eventType, aggregateId, ...)
│       ├── security/                  ←   JWT resource server config, roles, current-user helper
│       ├── audit/                     ←   audit_log writer, auditing config
│       ├── web/                       ←   correlation-id filter, request logging
│       ├── money/                     ←   Money value object (BigDecimal + currency + scale)
│       └── config/                    ←   @ConfigurationProperties classes (validated)
│
├── src/main/resources/
│   ├── application.yml                ← common config
│   ├── application-local.yml          ← local profile (Docker Compose hosts)
│   ├── application-aws.yml            ← (Day 12–13)
│   └── db/migration/                  ← Flyway: V1__create_customer.sql, V2__..., never edited once applied
│       └── seed/                      ← synthetic seed data (local profile only)
│
├── src/test/java/com/walletforge/walletbackend/
│   ├── customer/ wallet/ ledger/ ...  ← unit tests mirror main packages
│   ├── integration/                   ← API + DB tests with Testcontainers
│   ├── security/                      ← JWT / role / object-level auth tests
│   ├── concurrency/                   ← 20+ simultaneous debit tests, duplicate-key tests
│   └── kafka/                         ← publish/consume, duplicate, DLQ tests
│
├── docs/
│   ├── 00-START-HERE.md … 06-rules-checklist.md   ← planning files (this pack)
│   ├── ai-usage-log.md                ← required deliverable
│   ├── study/                         ← ONE study note per task (D03-01-..., D04-01-...)
│   ├── design/                        ← BRD, HLD, LLD, backlog, redis design
│   ├── database/                      ← ERD, data dictionary, queries/locking, query plans, migration guide
│   ├── api/                           ← API contract, error codes, Postman collection export
│   ├── events/                        ← Kafka event catalogue + JSON schemas, DLQ/replay runbook
│   ├── testing/                       ← test reports, performance results
│   ├── ops/                           ← runbooks, RCAs, dashboards/alerts, release & rollback checklist
│   └── jvm/                           ← heap/thread/GC notes
│
├── postman/                           ← wallet.postman_collection.json + environment (no secrets)
├── perf/                              ← k6 load-test scripts
├── infra/terraform/                   ← (Day 12–13) AWS infrastructure as code
└── .github/workflows/ci.yml           ← (Day 12–13) GitHub Actions pipeline
```

## What each layer inside a module does

| Layer | Contains | Rule |
|-------|----------|------|
| `api` | `@RestController`, request/response **records** (DTOs), mappers | Thin: validate input, call one service method, map the result. No business logic. Never return an entity. |
| `application` | `@Service` classes (use cases) | Owns `@Transactional` boundaries; orchestrates domain objects and repositories. |
| `domain` | JPA entities, enums, value objects, domain exceptions, business rules | The rules live here (e.g. `wallet.debit(amount)` refuses if it would go negative). |
| `infrastructure` | Spring Data repositories, Kafka/Redis/provider adapters | Talks to the outside world. |

## Module rules (how modules may talk to each other)

- A module may call another module **only through its `application` service**, never its repository or entities.
- `notification` never calls other modules directly; it only reacts to Kafka events.
- `ledger` calls `wallet` (lock + update balance) and `limit` (consume daily limit) inside one DB transaction.
- `shared` depends on nothing in the modules.

Later (Day 11) we can add an **ArchUnit** test that fails the build if a rule above is broken.

## Package name
`com.walletforge.walletbackend` — confirmed (a neutral name, not tied to your own name). This is also
the **Group Id** / root package you'll enter in Spring Initializr on Day 3 (see
`01-project-plan.md`, Day 3). Note it's deliberately different from the `wallet` *module* name inside it
(`com.walletforge.walletbackend.wallet`), so the project name and the module name never collide.
ad