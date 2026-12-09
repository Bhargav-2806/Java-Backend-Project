# Design Backlog — Day 2 Design Review

## Digital Wallet and Fund Transfer Backend

**Date:** 2026-12-08/09 · The design review promised by `01-project-plan.md` (Day 2, last row) against
`06-rules-checklist.md`. Full write-up of what was checked and changed: `docs/study/D02-01-design-review.md`.

---

## Confirmed decisions (carry these into Day 3)

- **Table name stays `transaction`** — not renamed. It's a valid PostgreSQL identifier, no quoting
  needed. `queries-and-locking.md` previously drifted to `wallet_transaction`; corrected to match.
- **No `503` response anywhere in the API.** A top-up always resolves to `201 COMPLETED`,
  `422 TOPUP_DECLINED`, or `202 PENDING` (timeout/circuit-open) — never a raw provider-failure status.
- **`processed_event` (Kafka inbox/dedup) is merged into `audit_log`**, via nullable `event_id`/`consumer`
  columns and a **partial unique index** `(event_id, consumer) WHERE event_id IS NOT NULL`. When writing
  the Flyway migration for `audit_log`, remember this index — a plain `UNIQUE` or composite PK won't work
  here because `audit_log` already has its own `id` primary key.
- **`wallet_limit` and `daily_limit_usage` stay as two separate tables** (merge was discussed and costed
  out — loses per-day history, adds lock contention, needs an explicit day-rollover check — and was not
  requested). If this reading is wrong, say so before Day 3 migrations are written.
- **Package name:** `com.walletforge.walletbackend` everywhere (folder-structure diagram had drifted to
  `com/bhargav/wallet/`; fixed).

## Open items before/during Day 3

- [ ] Rehearse explaining **why locking both wallets in ascending id order prevents deadlock** (asked
  during review, not yet confirmed back in your own words) — this is demo question #4/#12 territory.
- [ ] Rehearse explaining **why `GET /transfers/{id}` returns 404 instead of 403** for a transfer you have
  no relation to (object-level authorization / information-disclosure reasoning) — demo question #6.
- [ ] When writing the `audit_log` Flyway migration, include the partial unique index above.
- [ ] Nothing else outstanding — every other contradiction/gap found in the Day-2 review was fixed in the
  docs directly (see the study note for the full list).

## Not changed, considered and rejected

- Merging `transaction`/`transfer` into one table, or `idempotency_record`/`processed_event` into one
  "dedup" table — both blocked by the assignment naming these as separate baseline tables (§3.1-C) and/or
  separate graded labs (§4.2 vs §4.3).
- Pure event-sourcing (no stored `wallet.balance`) — would make the required reconciliation job (§3.1-G)
  meaningless, since there'd be nothing to reconcile against.
