# D02-01 · Day 2 design review (with Claude)

**Date:** 2026-12-08/09 · **Day:** 2 · **Checklist items covered:** the whole design pack against
`06-rules-checklist.md` sections A–D, and the "design review together" row in `01-project-plan.md` (Day 2).

## 1. What we reviewed

The entire Day 1–2 design pack (`docs/design/`, `docs/database/`, `docs/api/`, `docs/events/`,
`docs/05-architecture-and-diagrams.md`, `docs/04-folder-structure.md`) against assignment section 3.1
and the common standards in sections 1–2, looking specifically for anything **unnecessary, redundant,
contradictory, or missing** — no application code exists yet, so this was a documentation/design review,
not a code review.

## 2. Concepts in plain words

- **Modular monolith vs. microservices:** a database transaction only guarantees "all or nothing" inside
  *one* database. Splitting `wallet`/`ledger`/`limit` into separate services (each with its own database,
  which is the point of a microservice) would mean a transfer needs 3 network calls instead of 1
  transaction — and if the 3rd call fails after the first two succeeded, you get a debited wallet with no
  ledger proof of where the money went. Fixing that needs a "saga" (compensating/undo actions for every
  step) — a lot of machinery to replace something one Postgres transaction gives for free.
- **Lock ordering prevents deadlock:** always locking both wallets lowest-id-first, regardless of which
  is source/destination, means two opposite transfers (A→B and B→A) both ask for the same two locks in
  the same order — one just waits for the other, instead of each holding one lock the other needs.
- **Partial unique index:** a `UNIQUE` constraint that only applies to rows matching a `WHERE` clause
  (e.g. `WHERE event_id IS NOT NULL`) — lets one table enforce uniqueness on a *subset* of its rows
  without a table-wide composite primary key.
- **Why "extra" tables aren't automatically bloat:** each of `daily_limit_usage`, `processed_event`
  (pre-merge), and `reconciliation_result` solves one specific problem the baseline table list doesn't
  cover, and each is either a named lab requirement or supports a workflow (like "mark this resolved")
  that a log line can't.

## 3. How the review flowed

Read the assignment's section 3.1 + sections 1–2 in full → read every file in the design pack → went
through it with Bhargav section by section (business requirements/HLD → low-level design/database →
API/events/Redis → folder structure/process docs), explaining each finding, fixing clear mistakes
directly, and raising real design trade-offs as questions instead of silently deciding them.

## 4. Key fixes and decisions (with why)

**Clear bugs, fixed directly (not design choices — just the file disagreeing with itself or another file):**

| File | Bug | Fix |
|---|---|---|
| `04-folder-structure.md` | Folder tree showed `com/bhargav/wallet/`, but the same file's "Package name" section confirms `com.walletforge.walletbackend` | Fixed both path occurrences |
| `api-contract.md` | Top-up endpoint listed `WALLET_NOT_ACTIVE` under `403`; the error catalogue and the transfer endpoint (correctly) say `422` | Fixed |
| `api-contract.md` | Reverse endpoint listed `TRANSFER_NOT_COMPLETED` under `409`; the catalogue says `422` | Fixed |
| `05-architecture-and-diagrams.md` | `reconciliation_result` was documented in the data dictionary and used in the LLD, but missing from the actual ER diagram (the file even had a leftover "not drawn yet" note) | Added the entity + relationship |
| `05-architecture-and-diagrams.md` | Key-decisions table said optimistic `@Version` is kept on "customer/transfer" only; data dictionary also gives `wallet` a version column | Added `wallet` to the list |
| `api-contract.md` | Transfer endpoint's error list never mentioned `429`; status-code summary table was missing `429` entirely | Added both |

**Real decisions, made together (trade-offs explained, Bhargav chose):**

1. **`transaction` vs `wallet_transaction` naming** — `queries-and-locking.md` had already drifted to
   `wallet_transaction` while three other files said `transaction`. **Decision: keep `transaction`.**
   Fixed `queries-and-locking.md` and two footnotes to match.
2. **`503 PROVIDER_UNAVAILABLE`** — listed in `error-codes.md` for top-up, but the LLD/BRD always say a
   provider timeout or open circuit becomes `202 PENDING`, never a hard failure — so `503` was never
   actually reachable. **Decision: drop `503` entirely** (the honest, no-fabricated-failure behaviour the
   assignment's resilience table already asks for). Removed from `error-codes.md` and `api-contract.md`.
3. **`processed_event` (Kafka inbox/dedup) merged into `audit_log`** — Bhargav's call, to cut table count.
   Implemented with new nullable `event_id`/`consumer` columns on `audit_log` plus a **partial unique
   index** (`(event_id, consumer) WHERE event_id IS NOT NULL`), since `audit_log`'s own `id` primary key
   can't double as the dedup key the way `processed_event`'s composite primary key used to. Updated
   across 7 files (`erd.md`, `data-dictionary.md`, `queries-and-locking.md`, `high-level-design.md`,
   `low-level-design.md`, `event-catalogue.md`, `05-architecture-and-diagrams.md`).
4. **`wallet_limit` + `daily_limit_usage` merge** — costed out (loses per-day history; needs an explicit
   "is this a new day?" check instead of the current free "no row = zero" trick; adds lock contention
   between rare admin edits and every live transfer). **Left as two separate tables** — not requested
   after the trade-off was made concrete.

**Rejected outright (not a style choice — the assignment document itself blocks these):**
- Merging `transaction`/`transfer`, or `idempotency_record`/`processed_event` — both pairs are named as
  **separate** baseline tables (§3.1-C) and/or separate graded labs (§4.2 idempotency vs §4.3 outbox/inbox).
- Full event-sourcing (dropping stored `wallet.balance`) — would make the required reconciliation job
  (§3.1-G, "compares wallet balance to ledger-derived balance") meaningless.

## 5. Database changes arising from this review

See `docs/design/backlog.md` for the carry-forward list (table name, partial unique index reminder,
package name) to apply when the actual Flyway migration is written on Day 3.

## 6. How to verify these changes

No code yet — verification here means re-reading the updated files and confirming cross-references
agree: `grep -rn "wallet_transaction\|processed_event\|PROVIDER_UNAVAILABLE" docs/` should return either
nothing, or only the explanatory notes about these decisions (not a live reference needing that name).

## 7. What could go wrong (and did, here) — the patterns worth watching for generally

| Pattern | Example from this review |
|---|---|
| A decision made in prose, never propagated to the diagram/table that should reflect it | Package name decided in HLD, but the folder-structure tree never updated |
| One file jumps ahead of an "open question" the rest of the pack still shows as open | `queries-and-locking.md` already used `wallet_transaction` while the ERD still said "not yet decided" |
| A status/code listed in two places (an inline endpoint doc and a master catalogue) drifting apart | `WALLET_NOT_ACTIVE` and `TRANSFER_NOT_COMPLETED` status mismatches |
| A table referenced in prose/data dictionary but never actually drawn in the diagram | `reconciliation_result` missing from the ERD |
| A documented error code that's never actually reachable given the rest of the rules | `503` for top-up, when the LLD always resolves to `202 PENDING` |

## 8. Reviewer questions I should be able to answer

1. Q: Why can't `wallet`, `ledger`, and `limit` be three separate microservices? — **My answer:**
   _(fill in your own words before the demo)_
2. Q: Why does locking both wallets in ascending id order prevent deadlock? — **My answer:** _(asked
   during review, not yet confirmed back — revisit before the demo, see backlog)_
3. Q: Why does `GET /transfers/{id}` return 404 instead of 403 for a transfer you have no relation to? —
   **My answer:** _(asked during review, not yet confirmed back — revisit before the demo, see backlog)_
4. Q: Why does the `audit_log`/`processed_event` merge need a partial unique index instead of a normal
   primary key? — **My answer:** _(fill in your own words)_

## 9. Still confusing / to revisit

_(Bhargav: fill this in yourself — this review covered a lot in one sitting; note here whatever didn't
fully land yet, especially items 2 and 3 above.)_

## 10. AI usage for this task

Claude (this session) read the assignment document and the full design pack, cross-checked every file
against the assignment and against each other, fixed clear/mechanical contradictions directly, and raised
every actual design trade-off as a question rather than deciding it unilaterally. Bhargav made the calls
on: the `audit_log` merge, dropping `503`, and keeping the `transaction` name. Validation so far: internal
consistency only (cross-references now agree) — no running code or tests exist yet to validate against.
Also logged in `docs/ai-usage-log.md`.
