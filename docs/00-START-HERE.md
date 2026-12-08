# 00 · Start Here

Hi Bhargav. This file answers the 8 points from your message, tells you what you missed, and lists the
questions I need you to answer before we write any code.

---

## Your 8 points, answered

### 1. A clear plan of how we will do it
Full plan: [01-project-plan.md](01-project-plan.md). The short version:

- **We follow the assignment's 8-week timeline exactly** (Design → Core → Security/correctness →
  Kafka/Redis → Resilience → Quality/performance → AWS/CI-CD → Hardening/demo).
- **Week 1 is design only. No code.** The assignment says the database design must be done *before*
  persistence code, and reviewers mark the design pack as a deliverable.
- **From week 2 we build in thin vertical slices.** A "slice" is one feature going through every layer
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
list in [06-rules-checklist.md](06-rules-checklist.md). We tick items off as we go, and each weekly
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
(`docs/study/W2-01-create-customer.md`, `W2-02-create-wallet.md`, ...).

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
3. **Business requirement document with user stories and acceptance criteria** — a week-1 deliverable
   many people skip.
4. **Data dictionary** for every table (column, type, size, nullability, default, meaning, example value).
5. **Two EXPLAIN ANALYZE query-tuning exercises** and **one performance test** (p95/p99 latency).
6. **Three production incident simulations with RCA documents** (week 8).
7. **JVM notes** — heap dump, thread dump, GC logs. Needs practice, not just reading.
8. **AWS + Terraform + CI/CD** (week 7). Use only a training / free-tier account and set a billing
   alarm first. If you have no AWS access, the document allows documenting an approved local equivalent.
9. **Final demo recording or reviewer sign-off**, with the 16 demo questions practised in advance.
10. **Never put secrets in prompts to AI either** — the rule covers "documentation or AI prompts".

---

## My questions for you (please answer before week 2 starts)

| # | Question | My recommendation |
|---|----------|-------------------|
| 1 | Java 17 or Java 21? | **Java 21.** It is LTS, and it has virtual threads, record patterns and pattern-matching `switch`, which the rubric asks you to demonstrate. |
| 2 | Maven or Gradle? | **Maven.** More beginner tutorials, simpler to read (`pom.xml`), and your Mac already has a `~/.m2` folder so you've used it before. We'll use the Maven Wrapper (`./mvnw`) so the version is pinned. |
| 3 | Is **Docker Desktop** installed on your Mac? Which IDE do you use (I see an `IdeaProjects` folder, so IntelliJ)? | Docker Desktop + IntelliJ IDEA Community (free) or Ultimate if you have a student licence. |
| 4 | GitHub repository name and visibility? | `digital-wallet-backend`, **private** until the end (it's assessed work), then public for your portfolio if allowed. |
| 5 | How many hours per week can you spend? | The plan assumes ~15–20 h/week. If you have less, tell me and I'll reorder (never drop) items. |
| 6 | Do you have an **AWS account** you can use for week 7 (training / free tier)? | If not, we plan the "local equivalent + documented AWS architecture" route early. |
| 7 | Is there a reviewer / project lead who must **approve the week-1 design pack**? | If yes, send it to them at the end of week 1 before coding. |
| 8 | Single currency (e.g. PHP, since the client context is GCash) or multi-currency? | **Single currency per wallet, PHP default, scale 2.** Transfers only between wallets of the same currency. Keeps the ledger simple and still shows BigDecimal discipline. |
| 9 | Identity provider for JWT: a local simulator (self-signed tokens) or Keycloak in Docker? | **Keycloak in Docker.** It's a real OAuth2 server, so validating issuer/audience/expiry is genuine. A small token-issuer simulator is the fallback. |

Once you reply, I'll update these docs, and then (only with your go-ahead) create the GitHub repo and
make the first commit of this design pack.
