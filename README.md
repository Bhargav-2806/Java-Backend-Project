# Digital Wallet and Fund Transfer Backend

Assignment 3.1 of the *Java Backend Deep Dive* programme, built solo by Bhargav as a 14-day sprint (the assignment's 8 phases, compressed).

The wallet backend keeps customer wallets, balances and an **auditable, ledger-first** record of every
money movement. Customers can add simulated funds, transfer money between wallets, look at their
transactions and request reversals. There is no frontend: everything is driven through REST APIs
(Postman / cURL).

> **Status:** Day 3 (Phase 2: Core Java/Spring). Project skeleton, local Docker dependencies, all
> Flyway migrations and the first API slice (create customer + KYC simulation) exist; see
> [`docs/study/D03-01-project-foundation-and-customer-slice.md`](docs/study/D03-01-project-foundation-and-customer-slice.md).
> Start with [`docs/00-START-HERE.md`](docs/00-START-HERE.md) for the full picture.

## Run it locally

```bash
# 1. Start Postgres, Kafka, Redis and Keycloak (Kafka/Redis/Keycloak aren't used by the app yet —
#    they're here now so Day 3's docker-compose deliverable is complete).
docker compose up -d
docker compose ps   # wait until db/redis show "healthy"

# 2. Run the app against the local profile (reads application-local.yml).
mvn spring-boot:run -Dspring-boot.run.profiles=local
# (or: open the project in IntelliJ, edit the run configuration's "Active profiles" to `local`, run
# WalletBackendApplication)

# 3. Try it — register a customer, then simulate KYC verification:
curl -s -X POST localhost:8080/api/v1/customers \
  -H 'Content-Type: application/json' \
  -d '{"fullName":"Juan Dela Cruz","email":"juan@example.test","phone":"+639171234567"}' | jq

curl -s -X POST localhost:8080/api/v1/customers/<id-from-above>/kyc-decision \
  -H 'Content-Type: application/json' -d '{"kycStatus":"VERIFIED"}' | jq

# API docs: http://localhost:8080/swagger-ui.html
# Health:   http://localhost:8080/actuator/health

# Run the tests:
mvn test
```

## Look at the database

The app itself never creates tables — Flyway does that (see `src/main/resources/db/migration/`),
the moment the app starts against the `local` profile. Three ways to see what's actually in Postgres
after that:

**Option A — a terminal, no extra tools (quickest):**
```bash
docker compose exec db psql -U wallet_app -d walletdb
```
Then at the `walletdb=#` prompt:
```sql
\dt                          -- list every table
\d customer                  -- show one table's columns/constraints/indexes in detail
SELECT * FROM customer;      -- see the 6 seed customers (once you've run the app once)
SELECT id, full_name, email, status, kyc_status FROM customer;
\q                            -- quit back to the shell
```

**Option B — IntelliJ's built-in Database tool (if you're already in IntelliJ):**
View → Tool Windows → Database → `+` → Data Source → PostgreSQL. Host `localhost`, port `5432`,
database `walletdb`, user `wallet_app`, password `wallet_app_password` (from `.env.example` — change
it in `.env` if you ever customize it). Test Connection, then OK. You get a clickable tree of every
table and can double-click `customer` to see its rows in a grid, or right-click → open a SQL console.

**Option C — DBeaver** (installed per `docs/03-prerequisites.md`): New Database Connection →
PostgreSQL → same host/port/db/user/password as above.

All three are looking at the exact same Postgres container — nothing to keep in sync, pick whichever
is fastest for you. `docker compose down -v` (note the `-v`) wipes the data volume if you ever want a
completely fresh database; plain `docker compose down` keeps the data.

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
