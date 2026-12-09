# Database Design — ERD, Cardinality and Normalization

## Digital Wallet and Fund Transfer Backend

**Day:** 1 · The Mermaid ER diagram itself lives in
[`../05-architecture-and-diagrams.md`](../05-architecture-and-diagrams.md#3-erd-first-draft) so it isn't
duplicated. This file explains the relationships, cardinality, optionality and normalization reasoning
behind that diagram. The column-by-column data dictionary is a separate file (Day 2):
`data-dictionary.md`.

---

## 1. Conceptual model (in one paragraph)

A **customer** can own several **wallets** (one per currency, though we start with one currency). Every
movement of money is a **transaction**, made up of two or more **ledger entries** that always balance
(debits = credits). A **transfer** is a transaction between two wallets and carries its own lifecycle
status. **Limits** cap how much a wallet can move per transaction and per day. **Notifications** are
created from events about customer/wallet activity. **Idempotency records**, the **outbox**, the
**inbox** (consumer-side dedup rows, now merged into the **audit log** — see the Day-2 design review
study note for why) and the **audit log** itself are cross-cutting tables that make the whole system
safe under retries, crashes and duplicate delivery.

## 2. Relationships: cardinality and optionality

| Relationship | Cardinality | Optional? | Enforced by |
|---|---|---|---|
| customer → wallet | 1 customer : 0..N wallets | Wallet is optional until created | FK `wallet.customer_id NOT NULL`; `UNIQUE(customer_id, currency)` caps it to one per currency |
| wallet → wallet_limit | 1 : 1 | Every wallet has exactly one limit row (created with the wallet) | FK `wallet_limit.wallet_id NOT NULL UNIQUE` |
| wallet → daily_limit_usage | 1 : 0..N | Optional — a row only exists for days the wallet was used | Composite PK `(wallet_id, usage_date)`, FK to wallet |
| transaction → ledger_entry | 1 : 2..N (always ≥2, always balanced) | Mandatory — a transaction with no entries is meaningless | FK `ledger_entry.transaction_id NOT NULL`; application invariant: sum(debits) = sum(credits) |
| transaction → transfer | 1 : 0..1 | Optional — only `TRANSFER`/`REVERSAL` type transactions have a transfer row; `TOP_UP` does not | FK `transfer.transaction_id NOT NULL UNIQUE` |
| wallet → ledger_entry | 1 : 0..N | Optional until the wallet transacts | FK `ledger_entry.wallet_id NOT NULL` |
| wallet → transfer (as source) | 1 : 0..N | Optional | FK `transfer.source_wallet_id NOT NULL` |
| wallet → transfer (as destination) | 1 : 0..N | Optional | FK `transfer.destination_wallet_id NOT NULL`; `CHECK (source_wallet_id <> destination_wallet_id)` |
| transfer → transfer (reversal) | 1 : 0..1 (self-referencing) | Optional — most transfers are never reversed | FK `transfer.reversal_of_transfer_id` nullable, `UNIQUE` (a transfer can be reversed at most once) |
| customer → notification | 1 : 0..N | Optional | FK `notification.customer_id NOT NULL` |

**Why no many-to-many here:** this domain has no natural M:N relationship (a wallet doesn't belong to
many customers, a transaction doesn't span many unrelated transfers). The closest thing — "a transaction
has many ledger entries" — is a clean 1:N, not M:N, because entries don't exist independently of their
transaction.

## 3. Normalization

### 1NF (atomic columns, no repeating groups)
All tables already satisfy 1NF: every column holds a single value (no comma-separated lists, no arrays of
amounts). Example of what we *avoided*: storing `debit_amount` and `credit_amount` as two columns on one
`transfer` row would hide the fact that these are really two separate, independently auditable
**ledger_entry** rows — we model them as rows, not columns, specifically so the ledger stays an
append-only, immutable list.

### 2NF (no partial dependency on part of a composite key)
Only `daily_limit_usage` has a composite primary key `(wallet_id, usage_date)`. Its one non-key column,
`used_amount`, depends on **both** parts of the key together (today's usage for *this* wallet) — not on
either part alone — so 2NF holds.

### 3NF (no transitive dependency on a non-key column)
Checked table by table:
- `wallet.balance` depends only on `wallet.id`, not on some other non-key column. (See the deliberate
  denormalization note below — this is the one value we *compute and store* rather than derive on every
  read, and we document why.)
- `transfer.currency` — this duplicates `transaction.currency` for the same logical transaction. This is
  a **deliberate, documented denormalization** (see below), not an accidental 3NF violation.
- No other table stores a value derivable from another non-key column in the same table.

### Deliberate denormalization (and how we keep it consistent)

| Denormalized value | Why we keep it anyway | How consistency is maintained |
|---|---|---|
| `wallet.balance` (instead of always summing `ledger_entry`) | A balance check on every transfer would otherwise require scanning and summing all historical ledger entries for that wallet — slow as history grows, and it's the single most-read value in the system | Updated **only** inside the same DB transaction that inserts the matching ledger entries (§5.3 of the LLD); a `CHECK (balance >= 0)` constraint and the nightly **reconciliation job** (comparing it against `SUM(ledger_entry)`) catch any drift |
| `transfer.amount` / `transfer.currency` (duplicating the parent `transaction`) | Lets us query "all transfers over ₱10,000" or "all PHP transfers" without a join, and keeps the transfer row self-describing for the API | Both are written once, in the same transaction, and never updated afterwards (ledger entries are immutable, so there's nothing to drift) |
| `ledger_entry.balance_after` | A per-entry audit convenience (shows the running balance at that point in history) without recomputing it later | Written once at insert time from the balance update already happening in the same transaction; never updated |

We are not denormalizing anything that could silently drift without a defined repair mechanism — every
one of the above has either a constraint or a scheduled job (or both) backing it.

## 4. Primary key and ID strategy

- All entity tables use `UUID` primary keys (`gen_random_uuid()` or application-generated UUIDv7-style
  for better index locality — decided in the migration script, Day 3).
- Why not auto-increment `BIGSERIAL`? UUIDs avoid leaking the row count/creation order to API clients,
  and work cleanly if we ever need to generate an id client-side (e.g. for idempotent retries) before the
  INSERT succeeds.
- `daily_limit_usage` uses a natural composite key `(wallet_id, usage_date)` instead (see its row above
  and the data dictionary), because it is a lookup table, not a business entity with its own identity.
- The Kafka consumer inbox/dedup check now lives as extra nullable columns (`event_id`, `consumer`) on
  `audit_log`, backed by a **partial unique index** `(event_id, consumer) WHERE event_id IS NOT NULL` —
  not a composite primary key, because `audit_log` keeps its own `id` UUID primary key for every other
  (non-dedup) row it stores.

## 5. Indexing plan (preview — full list with query justification in `data-dictionary.md`)

| Table | Index | Query it serves |
|---|---|---|
| wallet | `UNIQUE(customer_id, currency)` | enforce one wallet per currency; also serves "find my PHP wallet" |
| ledger_entry | `(wallet_id, created_at)` | wallet statement / history, newest first |
| ledger_entry | `(transaction_id)` | fetch both sides of a transaction (balance check) |
| transfer | `(source_wallet_id, created_at)`, `(destination_wallet_id, created_at)` | "my sent/received transfers" |
| transaction | `(status, type)` | reconciliation job's scan of completed transactions |
| idempotency_record | `UNIQUE(customer_id, idem_key)` | the idempotency check itself |
| outbox_event | `(status, created_at)` | publisher's "find pending rows" scan |
| notification | `UNIQUE(source_event_id)` | de-dup at the notification layer as a second safety net |

Every index above trades a small amount of write cost and storage for making a *named, real* query fast —
none are speculative.

## 6. What's next (Day 2)
- `data-dictionary.md`: every column, type, size, nullability, default, meaning, example value.
- `queries-and-locking.md`: the 5 most important SQL queries, transaction boundaries and locking per
  operation (expands on LLD §5–6 with actual SQL).
