# 00 · Start Here

Hi Bhargav. This file answers the 8 points from your message, tells you what you missed, and lists the
questions I need you to answer before we write any code.

---

## Your 8 points, answered

### 1. A clear plan of how we will do it
Full plan: [01-project-plan.md](01-project-plan.md). The short version:

- **We follow the assignment's 8 phases in the same order** (Design → Core → Security/correctness →
  Kafka/Redis → Resilience → Quality/performance → AWS/CI-CD → Hardening/demo), compressed into a
  **14-day sprint** because you want to finish in 1–2 weeks. Nothing graded is dropped.
- **Days 1–2 are design only. No code.** The assignment says the database design must be done *before*
  persistence code, and reviewers mark the design pack as a deliverable.
- **From Day 3 we build in thin vertical slices.** A "slice" is one feature going through every layer
  (migration → entity → repository → service → controller → test → study note) before we start the
  next one. Example: "create customer" end to end, then "create wallet" end to end, and so on. This is
  better than building "all entities", then "all services", because you get something that runs every
  day and you understand each layer in context.
- **One modular monolith, not microservices.** One Spring Boot application with five clearly separated
  modules (customer, wallet, ledger/transfer, limit, notification). The assignment explicitly says not
  to add microservices just to increase service count; you will explain this choice in your demo.
  Notification talks to the rest only through Kafka, so it *could* be split out later.

### 2. Following the main assignment document's rules
Every rule, standard, lab, deliverable and demo question from the document is turned into a tick-box
list in [06-rules-checklist.md](06-rules-checklist.md). We tick items off as we go, and each day
review starts by checking that list. The design rule that matters most for 3.1:
**never report a transfer as successful before both ledger sides (debit and credit) are committed.**

### 3. Code with explanation sentences
Agreed. Every class we write will have:
- a class-level Javadoc comment saying *what it is for* and *which rule from the assignment it satisfies*;
- short comments on any line that is non-obvious (locking, transactions, BigDecimal rounding, Kafka keys);
- no comments that just repeat the code (`i++ // increment i` teaches nothing).

Example of the style we will use:

```java
/**
 * Moves money between two wallets using the ledger-first rule.
 * Assignment 3.1 (H): a transfer is only COMPLETED after BOTH ledger entries are committed.
 */
@Transactional(isolation = Isolation.READ_COMMITTED)
public TransferResult transfer(TransferCommand cmd) {
    // Lock both wallets in a fixed order (lowest id first) so two opposite transfers
    // (A→B and B→A) can never deadlock each other.
    ...
}
```

### 4. Mindset
See [02-mindset.md](02-mindset.md). Most important line: **"If I can't explain it, it isn't done."**

### 5. A .md study file for every task
Yes. Every task gets a note in `docs/study/` using [the template](study/_TEMPLATE.md):
what we built, the concepts behind it in plain words, the key code, how to test it, the questions a
reviewer could ask you, and your own answers. They are numbered so they read like a book
(`docs/study/D03-01-create-customer.md`, `D04-01-create-wallet.md`, ...). The first one is already
there: [D00-01-currency-and-login-decisions.md](study/D00-01-currency-and-login-decisions.md).

### 6. Project folder design
See [04-folder-structure.md](04-folder-structure.md). Package-by-module (`customer/`, `wallet/`,
`ledger/`, `limit/`, `notification/`), with layers *inside* each module, plus `shared/` for cross-cutting
code (errors, idempotency, outbox, security, correlation ids).

### 7. Diagrams + GitHub
See [05-architecture-and-diagrams.md](05-architecture-and-diagrams.md): architecture, module
dependencies, ERD, top-up and transfer sequences, transfer state machine, outbox/inbox flow, reversal.
They are Mermaid, so they render on GitHub as soon as we push. Connecting GitHub: once you connect it,
I will **ask you before** creating the repository or pushing anything.

### 8. Prerequisites
See [03-prerequisites.md](03-prerequisites.md): JDK 21, IntelliJ IDEA, Maven, Git, Docker Desktop
(for PostgreSQL, Kafka, Redis), Postman, a database client, plus the Java and Spring concepts to revise,
each with a Terminal command to check it on your Mac.

---

## Things you didn't mention but the assignment requires

These are easy to forget and cost marks:

1. **AI usage log** — a required deliverable. You must record, at a high level, what you asked AI to do
   and how *you* reviewed and validated it. I started it for you: [ai-usage-log.md](ai-usage-log.md).
   Update it every session (5 minutes, honestly written).
2. **You must explain every major class, query, event, test and decision yourself.** Failing this is a
   "critical failure" in the rubric, even if the code works. That's why we do study notes and
   explain-back sessions.
3. **Business requirement document with user stories and acceptance criteria** — a Day-1 deliverable
   many people skip.
4. **Data dictionary** for every table (column, type, size, nullability, default, meaning, example value).
5. **Two EXPLAIN ANALYZE query-tuning exercises** and **one performance test** (p95/p99 latency).
6. **Three production incident simulations with RCA documents** (Day 14).
7. **JVM notes** — heap dump, thread dump, GC logs. Needs practice, not just reading.
8. **AWS + Terraform + CI/CD** (Days 12–13). Use only a training / free-tier account and set a billing
   alarm first. If you have no AWS access, the document allows documenting an approved local equivalent.
9. **Final demo recording or reviewer sign-off**, with the 16 demo questions practised in advance.
10. **Never put secrets in prompts to AI either** — the rule covers "documentation or AI prompts".

---

## Your answers (8 December 2026) and what they change

| # | Question | Your answer | What it means for the plan |
|---|----------|-------------|-----------------------------|
| 1 | Java version | **Java 21** | Records, sealed types, pattern-matching `switch` and virtual threads are all available to show in the rubric. |
| 2 | Build tool | **Maven** | We use the Maven Wrapper (`./mvnw`) so the Maven version is pinned in the repo. |
| 3 | Docker installed? | **Yes** | PostgreSQL, Kafka, Redis and Keycloak run from one `docker-compose.yml` (Day 3). |
| 4 | GitHub repo | **github.com/Bhargav-2806/Java-Backend-Project** (public) | Public means anyone can read it, so secrets discipline matters even more: a `.gitignore` for `.env`, only `.env.example` committed, and AWS access from GitHub Actions through OIDC, never stored keys. |
| 5 | Timeline | **As fast as possible, ideally 1–2 weeks** | The plan is now a **14-day sprint** ([01-project-plan.md](01-project-plan.md)); a realistic finish is 14–18 days. Explanation is never skipped to save time. |
| 6 | AWS | **Ready** | Phase 7 (Days 12–13) deploys for real. First step there: a billing alarm. |
| 7 | Reviewers | **You and me** | We do the design review together at the end of Day 2 before any code. |
| 8 | Currency | Not sure yet | **Going with single currency (PHP) for now.** Explained in [the decision note](study/D00-01-currency-and-login-decisions.md); you can change it before Day 3. |
| 9 | Login / tokens | Not sure yet | **Going with Keycloak for now**, with self-signed test tokens in automated tests. Same note; you can change it before Day 6. |

## Next step

With your go-ahead, I'll connect this folder to your GitHub repository and push this planning pack
as the first commit. Then Day 1 (design) starts.
