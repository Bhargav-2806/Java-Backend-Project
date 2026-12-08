# Digital Wallet and Fund Transfer Backend

Assignment 3.1 of the *Java Backend Deep Dive* programme, built solo by Bhargav as a 14-day sprint (the assignment's 8 phases, compressed).

The wallet backend keeps customer wallets, balances and an **auditable, ledger-first** record of every
money movement. Customers can add simulated funds, transfer money between wallets, look at their
transactions and request reversals. There is no frontend: everything is driven through REST APIs
(Postman / cURL).

> **Status:** Day 1 (Design). No application code yet. Start with [`docs/00-START-HERE.md`](docs/00-START-HERE.md).

## Study files (read in this order)

| # | File | What it teaches you |
|---|------|---------------------|
| 0 | [docs/00-START-HERE.md](docs/00-START-HERE.md) | Answers to your 8 questions, and the questions I have for you |
| 1 | [docs/01-project-plan.md](docs/01-project-plan.md) | The 14-day plan, day by day, with exit evidence |
| 2 | [docs/02-mindset.md](docs/02-mindset.md) | How to think and work so you can explain every line |
| 3 | [docs/03-prerequisites.md](docs/03-prerequisites.md) | Tools to install, how to check them on your Mac, concepts to revise |
| 4 | [docs/04-folder-structure.md](docs/04-folder-structure.md) | The project folder layout and why each folder exists |
| 5 | [docs/05-architecture-and-diagrams.md](docs/05-architecture-and-diagrams.md) | Architecture, ERD, transfer sequence, state machine, outbox flow |
| 6 | [docs/06-rules-checklist.md](docs/06-rules-checklist.md) | Every rule and deliverable from the assignment as a tick-box list |
| – | [docs/design/business-requirements.md](docs/design/business-requirements.md) | Day 1: actors, user stories, acceptance criteria |
| – | [docs/design/high-level-design.md](docs/design/high-level-design.md) | Day 1: architecture decisions, data ownership, consistency model |
| – | [docs/design/low-level-design.md](docs/design/low-level-design.md) | Day 1: exact business rules (money, transfers, limits, idempotency, reversal) |
| – | [docs/database/erd.md](docs/database/erd.md) | Day 1: cardinality, normalization, denormalization reasoning |
| – | [docs/database/data-dictionary.md](docs/database/data-dictionary.md) | Day 2: every column of every table |
| – | [docs/database/queries-and-locking.md](docs/database/queries-and-locking.md) | Day 2: top-5 SQL, transaction boundaries, locking per operation |
| – | [docs/api/api-contract.md](docs/api/api-contract.md) | Day 2: all 8 endpoints in full detail |
| – | [docs/api/error-codes.md](docs/api/error-codes.md) | Day 2: the error contract and full error code catalogue |
| – | [docs/events/event-catalogue.md](docs/events/event-catalogue.md) | Day 2: the 8 Kafka events, keys, retry, DLQ, dedup |
| – | [docs/design/redis-design.md](docs/design/redis-design.md) | Day 2: cache-aside balance view + rate limiting, justified |
| – | [docs/study/D00-01-currency-and-login-decisions.md](docs/study/D00-01-currency-and-login-decisions.md) | Study note: single currency (PHP) and Keycloak, explained |
| – | [docs/study/_TEMPLATE.md](docs/study/_TEMPLATE.md) | The template every task's study note will follow |
| – | [docs/ai-usage-log.md](docs/ai-usage-log.md) | Required deliverable: log of how AI was used and reviewed |

The diagrams are written in **Mermaid**. GitHub renders them automatically. In IntelliJ or VS Code,
install a Mermaid / Markdown preview plugin to see them locally.

## Tech stack (confirmed 8 Dec 2026)

Java 21 · Spring Boot 4.1.x · Maven · PostgreSQL 16 · Flyway · Kafka · Redis · Spring Security (JWT
resource server) · Resilience4j · JUnit 5 · Mockito · Testcontainers · Docker Compose (local only) ·
OpenAPI/Swagger · Postman · GitHub Actions · Terraform (AWS, Days 12–13). Single currency (PHP) for now.

## Ground rules (from the assignment)

- Synthetic data only. No real customer accounts, payment rails or production systems.
- **Never** commit secrets (passwords, tokens, keys). They live in environment variables or a local `.env` that git ignores.
- No Kubernetes / Helm / Argo CD. Docker is only for local dependencies or packaging.
- You must be able to explain every class, query, event, test and design decision yourself.
