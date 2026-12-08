# 03 · Prerequisites

Everything you need before week 2, and how to check each item on your Mac (Apple Silicon). Open the
**Terminal** app and run the check command. If the output looks like the "expected" column, tick it.

## Part A · Tools

| ✔ | Tool | Why we need it | Check command | Expected |
|---|------|----------------|---------------|----------|
| ☐ | **Homebrew** | Installs everything else | `brew --version` | `Homebrew 4.x` |
| ☐ | **JDK 21** (Eclipse Temurin) | Compiles and runs Java 21 | `java -version` | `openjdk version "21..."` |
| ☐ | | See all installed JDKs | `/usr/libexec/java_home -V` | a line containing `21` |
| ☐ | **Maven** (wrapper later) | Builds the project, manages libraries | `mvn -v` | `Apache Maven 3.9.x ... Java version: 21` |
| ☐ | **Git** | Version control | `git --version` | `git version 2.x` |
| ☐ | Git identity | Commits show your name | `git config --global user.name` and `git config --global user.email` | your name / email |
| ☐ | **GitHub account + CLI** (optional) | Push code, run GitHub Actions | `gh --version` | `gh version 2.x` |
| ☐ | **Docker Desktop** | Runs PostgreSQL, Kafka, Redis, Keycloak locally | `docker --version` and `docker compose version` | `Docker version 2x...`, `Docker Compose version v2...` |
| ☐ | Docker works | Daemon is running | `docker run --rm hello-world` | "Hello from Docker!" |
| ☐ | Docker memory | Kafka + Postgres + Redis + Keycloak need room | Docker Desktop → Settings → Resources | **at least 6 GB RAM** |
| ☐ | **IntelliJ IDEA** (Community is fine) | Java IDE, debugger | open it → *About IntelliJ IDEA* | 2025.x or newer |
| ☐ | **Postman** | Call the APIs, build the collection deliverable | open the app | (you already have a `~/Postman` folder) |
| ☐ | DB client: **DBeaver** or IntelliJ's Database tool | Look at tables, run `EXPLAIN ANALYZE` | open it | — |
| ☐ | `psql` (optional) | Command-line SQL | `psql --version` | `psql (PostgreSQL) 16.x` |
| ☐ | **jq** (optional) | Pretty-print JSON in Terminal | `jq --version` | `jq-1.7` |
| ☐ | Week 6: **k6** | Load testing | `k6 version` | `k6 v0.x/1.x` |
| ☐ | Week 7: **AWS CLI** + **Terraform** | Cloud deploy | `aws --version`, `terraform -version` | `aws-cli/2.x`, `Terraform v1.x` |

### Install commands (only for what's missing)

```bash
# Homebrew (if missing) — see https://brew.sh for the official one-line installer

brew install --cask temurin@21          # JDK 21
brew install maven git gh jq
brew install --cask docker              # Docker Desktop, then open it once from Applications
brew install --cask intellij-idea-ce    # IntelliJ Community
brew install --cask postman dbeaver-community
brew install libpq && brew link --force libpq   # psql client only
# later:
brew install k6 awscli terraform
```

After installing the JDK, make sure Terminal uses it:

```bash
echo 'export JAVA_HOME=$(/usr/libexec/java_home -v 21)' >> ~/.zshrc
source ~/.zshrc
java -version
```

> You don't install PostgreSQL, Kafka, Redis or Keycloak directly on the Mac. They will run as Docker
> containers from a `docker-compose.yml` that we write in week 2. This keeps your Mac clean and makes
> the setup repeatable for a reviewer.

## Part B · Accounts

- ☐ GitHub account, connected to Claude (you said you'll do this).
- ☐ Week 7: AWS account (training/free tier) **with a billing alarm set before anything else**.

## Part C · Concepts to revise (with a self-check question)

Revise these in week 1 in the evenings. If you can answer the self-check in 2–3 sentences, you're ready.

### Core Java
| Topic | Self-check question |
|-------|---------------------|
| OOP + SOLID | Why should `TransferService` depend on a `WalletRepository` *interface* rather than a concrete class? |
| Immutability | How would you make a `LedgerEntry` class that can never change after creation? |
| Collections | When would you choose `HashMap` vs `TreeMap`? What's the cost of `ArrayList.get` vs `LinkedList.get`? |
| Generics | What does `List<? extends Number>` allow and forbid? |
| Exceptions | Checked vs unchecked? Why wrap a low-level exception but keep the cause? |
| Streams | Sum a list of `BigDecimal` amounts with a stream. |
| Records / sealed / switch | Write a `sealed interface TransferResult` with `Completed` and `Failed` records and switch over it. |
| `BigDecimal` | Why is `0.1 + 0.2 != 0.3` with `double`? What do `setScale(2, RoundingMode.HALF_EVEN)` and `compareTo` vs `equals` do? |
| `java.time` | Difference between `Instant`, `LocalDate` and `ZonedDateTime`? Which one marks "today" for a daily limit? |
| Concurrency | What is a race condition? What do `synchronized`, `AtomicLong`, `ExecutorService`, `CompletableFuture` and `CountDownLatch` do? |
| JVM | Heap vs stack vs metaspace; what is GC? |

### Spring / backend
| Topic | Self-check question |
|-------|---------------------|
| Dependency injection | Why constructor injection over `@Autowired` on fields? |
| Spring Boot basics | What do `@SpringBootApplication`, `application.yml` and profiles do? |
| Spring MVC / REST | `@RestController`, `@PathVariable`, `@RequestBody`, `ResponseEntity`; when to return 201 vs 200 vs 202? |
| Bean Validation | `@NotNull`, `@Positive`, `@Valid`; where do field errors go? |
| JPA / Hibernate | Entity, `@Id`, `@ManyToOne`, LAZY vs EAGER, what is N+1? |
| Transactions | What does `@Transactional` do? Why doesn't it work when a method calls another method in the same class? |
| SQL | `JOIN`, `GROUP BY`, indexes, `SELECT ... FOR UPDATE`, isolation levels (READ COMMITTED vs REPEATABLE READ) |
| HTTP | Methods, status codes, headers (`Authorization`, `Idempotency-Key`) |
| JSON | How Jackson turns a record into JSON |

### Will learn during the project (no need to pre-study)
Flyway, Kafka, Redis, outbox/inbox, JWT/OAuth2, Resilience4j, Testcontainers, k6, Terraform, AWS.

## Part D · Recommended free resources
- Spring Boot reference docs and the official "Getting Started" guides (spring.io/guides).
- *Baeldung* articles for specific how-tos (transactions, locking, JPA).
- PostgreSQL docs: "Explicit Locking" and "Using EXPLAIN".
- Apache Kafka "Introduction" page; Confluent's free Kafka 101 course.
