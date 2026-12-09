# Data Dictionary

## Digital Wallet and Fund Transfer Backend

**Day:** 2 · Every column, for every table in [`erd.md`](erd.md). Types are PostgreSQL types; the Java
type is what the JPA entity will use. "Example" is a synthetic value, never real data.

Legend: **PK** primary key · **FK** foreign key · **UK** unique constraint · **NN** not null

---

## customer

| Column | Type (PG) | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Unique customer id | `b3f1...` |
| full_name | VARCHAR | `String` | 150 | NN | — | Customer's display name | `Juan Dela Cruz` |
| email | VARCHAR | `String` | 254 | NN, UK | — | Login/contact email | `juan.delacruz@example.com` |
| phone | VARCHAR | `String` | 20 | NN, UK | — | Contact phone, E.164 | `+639171234567` |
| status | VARCHAR | enum `CustomerStatus` | 20 | NN | `'ACTIVE'` | `ACTIVE` \| `SUSPENDED` \| `CLOSED` | `ACTIVE` |
| kyc_status | VARCHAR | enum `KycStatus` | 20 | NN | `'PENDING'` | `PENDING` \| `VERIFIED` \| `REJECTED` (simulated) | `VERIFIED` |
| version | BIGINT | `long` | — | NN | `0` | Optimistic lock version | `3` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | Row creation time | `2026-12-08T09:00:00Z` |
| updated_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | Last update time | `2026-12-08T09:05:00Z` |
| created_by | VARCHAR | `String` | 100 | NN | `'system'` | Actor who created the row | `self-registration` |
| updated_by | VARCHAR | `String` | 100 | NN | `'system'` | Actor who last updated the row | `ops-user-4` |

**Constraints:** `CHECK (status IN ('ACTIVE','SUSPENDED','CLOSED'))`,
`CHECK (kyc_status IN ('PENDING','VERIFIED','REJECTED'))`.

---

## wallet

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Unique wallet id | `7ac2...` |
| customer_id | UUID | `UUID` (FK → customer.id) | — | NN | — | Owning customer | `b3f1...` |
| currency | CHAR | `String` | 3 | NN | `'PHP'` | ISO 4217 currency code | `PHP` |
| status | VARCHAR | enum `WalletStatus` | 20 | NN | `'ACTIVE'` | `ACTIVE` \| `FROZEN` \| `CLOSED` | `ACTIVE` |
| balance | NUMERIC | `BigDecimal` | 19,2 | NN | `0.00` | Current authoritative balance | `1500.00` |
| is_system | BOOLEAN | `boolean` | — | NN | `false` | True only for the system funding wallet | `false` |
| version | BIGINT | `long` | — | NN | `0` | Optimistic lock (used for status changes; balance uses pessimistic locking, see `queries-and-locking.md`) | `12` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |
| updated_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |

**Constraints:** `UNIQUE (customer_id, currency)`, `CHECK (balance >= 0 OR is_system = true)`,
`CHECK (status IN ('ACTIVE','FROZEN','CLOSED'))`.
**Indexes:** `idx_wallet_customer (customer_id)`.

---

## wallet_limit

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Row id | `9c0e...` |
| wallet_id | UUID | `UUID` (FK → wallet.id) | — | NN, UK | — | Wallet this limit applies to | `7ac2...` |
| per_txn_limit | NUMERIC | `BigDecimal` | 19,2 | NN | `50000.00` | Max amount per single transfer | `50000.00` |
| daily_limit | NUMERIC | `BigDecimal` | 19,2 | NN | `200000.00` | Max total amount per business day | `200000.00` |
| updated_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |
| updated_by | VARCHAR | `String` | 100 | NN | `'system'` | Who last changed the limit (Admin only) | `admin-1` |

**Constraints:** `CHECK (per_txn_limit > 0)`, `CHECK (daily_limit >= per_txn_limit)`.

---

## daily_limit_usage

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| wallet_id | UUID | `UUID` (FK → wallet.id) | — | NN, PK (part 1) | — | Wallet | `7ac2...` |
| usage_date | DATE | `LocalDate` | — | NN, PK (part 2) | — | Business day (`Asia/Kolkata`) | `2026-12-08` |
| used_amount | NUMERIC | `BigDecimal` | 19,2 | NN | `0.00` | Sum consumed so far that day | `3200.00` |
| updated_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |

**Constraints:** `PRIMARY KEY (wallet_id, usage_date)`, `CHECK (used_amount >= 0)`.
**Why no FK to wallet_limit:** the limit *value* can change over time; usage tracks consumption against
whatever the limit was at the moment, read fresh from `wallet_limit` on each check.

---

## transaction

> Note: `transaction` is a reserved-sounding word in SQL but valid as an identifier in PostgreSQL; the
> migration will decide whether to keep this name or use `wallet_transaction` to avoid any ORM/tooling
> friction — flagged in `erd.md` footnote.

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Unique transaction id | `1a2b...` |
| type | VARCHAR | enum `TransactionType` | 20 | NN | — | `TOP_UP` \| `TRANSFER` \| `REVERSAL` | `TRANSFER` |
| status | VARCHAR | enum `TransactionStatus` | 20 | NN | `'PENDING'` | `PENDING` \| `COMPLETED` \| `FAILED` | `COMPLETED` |
| amount | NUMERIC | `BigDecimal` | 19,2 | NN | — | Amount moved | `500.00` |
| currency | CHAR | `String` | 3 | NN | — | Currency of this transaction | `PHP` |
| correlation_id | VARCHAR | `String` | 64 | NN | — | Traces this transaction across logs/events | `corr-9f31...` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |

**Constraints:** `CHECK (amount > 0)`, `CHECK (type IN ('TOP_UP','TRANSFER','REVERSAL'))`,
`CHECK (status IN ('PENDING','COMPLETED','FAILED'))`.
**Indexes:** `idx_transaction_status_type (status, type)` — serves the reconciliation job's scan.

---

## ledger_entry (immutable — insert only, never updated or deleted)

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Entry id | `4d5e...` |
| transaction_id | UUID | `UUID` (FK → transaction.id) | — | NN | — | Groups the balanced entries of one transaction | `1a2b...` |
| wallet_id | UUID | `UUID` (FK → wallet.id) | — | NN | — | Wallet this entry posts to | `7ac2...` |
| direction | VARCHAR | enum `EntryDirection` | 6 | NN | — | `DEBIT` \| `CREDIT` | `DEBIT` |
| amount | NUMERIC | `BigDecimal` | 19,2 | NN | — | Always positive; direction says which way | `500.00` |
| currency | CHAR | `String` | 3 | NN | — | — | `PHP` |
| balance_after | NUMERIC | `BigDecimal` | 19,2 | NN | — | Wallet balance immediately after this entry (audit convenience, see `erd.md` denormalization note) | `1000.00` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | Insert-only — this *is* the entry's timestamp forever | `2026-12-08T09:10:00Z` |

**Constraints:** `CHECK (amount > 0)`, `CHECK (direction IN ('DEBIT','CREDIT'))`.
**Indexes:** `idx_ledger_wallet_created (wallet_id, created_at DESC)` (statement/history),
`idx_ledger_transaction (transaction_id)` (fetch both sides of one transaction).
**Table-level rule (enforced in code, not SQL):** for a given `transaction_id`,
`SUM(amount WHERE direction='DEBIT') = SUM(amount WHERE direction='CREDIT')`.

---

## transfer

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Transfer id (this is the `{transferId}` in the API) | `2b3c...` |
| transaction_id | UUID | `UUID` (FK → transaction.id) | — | NN, UK | — | The underlying balanced transaction | `1a2b...` |
| source_wallet_id | UUID | `UUID` (FK → wallet.id) | — | NN | — | Sender | `7ac2...` |
| destination_wallet_id | UUID | `UUID` (FK → wallet.id) | — | NN | — | Receiver | `8bd3...` |
| amount | NUMERIC | `BigDecimal` | 19,2 | NN | — | Denormalized from `transaction.amount` (see `erd.md`) | `500.00` |
| currency | CHAR | `String` | 3 | NN | — | Denormalized from `transaction.currency` | `PHP` |
| status | VARCHAR | enum `TransferStatus` | 20 | NN | `'INITIATED'` | `INITIATED` \| `COMPLETED` \| `FAILED` \| `REVERSED` | `COMPLETED` |
| failure_code | VARCHAR | `String` | 50 | NULL | — | Set only when `status = FAILED` | `INSUFFICIENT_FUNDS` |
| reversal_of_transfer_id | UUID | `UUID` (FK → transfer.id) | — | NULL, UK | — | Set only on a reversal transfer; points to the original | `2b3c...` |
| version | BIGINT | `long` | — | NN | `0` | Optimistic lock for status transitions | `2` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |
| updated_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |

**Constraints:** `CHECK (source_wallet_id <> destination_wallet_id)`, `CHECK (amount > 0)`,
`CHECK (status IN ('INITIATED','COMPLETED','FAILED','REVERSED'))`.
**Indexes:** `idx_transfer_source_created (source_wallet_id, created_at DESC)`,
`idx_transfer_destination_created (destination_wallet_id, created_at DESC)`.

---

## idempotency_record

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Row id | `5e6f...` |
| customer_id | UUID | `UUID` (FK → customer.id) | — | NN | — | Who sent the request | `b3f1...` |
| idem_key | VARCHAR | `String` | 100 | NN | — | Client-supplied `Idempotency-Key` header | `k-f8e2c1` |
| request_hash | VARCHAR | `String` | 64 | NN | — | SHA-256 of the canonical request body | `a94a8f...` |
| status | VARCHAR | enum `IdemStatus` | 20 | NN | `'IN_PROGRESS'` | `IN_PROGRESS` \| `COMPLETED` \| `FAILED` | `COMPLETED` |
| response_status | INT | `Integer` | — | NULL | — | HTTP status to replay | `201` |
| response_body | JSONB | `String`/`JsonNode` | — | NULL | — | Body to replay verbatim | `{"transferId":"2b3c..."}` |
| resource_id | UUID | `UUID` | — | NULL | — | Id of the thing created (transfer/transaction id) | `2b3c...` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |
| expires_at | TIMESTAMPTZ | `Instant` | — | NN | `now() + 24h` | Row may be purged/reused after this | `2026-12-09T09:00:00Z` |

**Constraints:** `UNIQUE (customer_id, idem_key)`.

---

## outbox_event

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| event_id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | Unique event id (also the Kafka message's `eventId`) | `6f7a...` |
| aggregate_type | VARCHAR | `String` | 30 | NN | — | `WALLET` \| `TRANSFER` | `TRANSFER` |
| aggregate_id | UUID | `UUID` | — | NN | — | The Kafka partition key | `2b3c...` |
| event_type | VARCHAR | `String` | 50 | NN | — | e.g. `TransferCompleted` | `TransferCompleted` |
| schema_version | INT | `int` | — | NN | `1` | Event schema version | `1` |
| payload | JSONB | `String`/`JsonNode` | — | NN | — | The event body | `{"transferId":"2b3c...",...}` |
| correlation_id | VARCHAR | `String` | 64 | NN | — | — | `corr-9f31...` |
| status | VARCHAR | enum `OutboxStatus` | 20 | NN | `'PENDING'` | `PENDING` \| `SENT` \| `FAILED` | `SENT` |
| attempts | INT | `int` | — | NN | `0` | Publish attempts so far | `1` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |
| sent_at | TIMESTAMPTZ | `Instant` | — | NULL | — | When successfully published | `2026-12-08T09:10:05Z` |

**Indexes:** `idx_outbox_status_created (status, created_at)` — the publisher's polling query.

---

## notification

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | — | `7g8h...` |
| customer_id | UUID | `UUID` (FK → customer.id) | — | NN | — | Recipient | `b3f1...` |
| source_event_id | UUID | `UUID` | — | NN, UK | — | The event that triggered this (second dedup safety net) | `6f7a...` |
| type | VARCHAR | `String` | 50 | NN | — | e.g. `TRANSFER_COMPLETED` | `TRANSFER_COMPLETED` |
| message | VARCHAR | `String` | 500 | NN | — | Human-readable text | `You received ₱500.00` |
| status | VARCHAR | enum `NotificationStatus` | 20 | NN | `'CREATED'` | `CREATED` \| `SENT` | `CREATED` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |

---

## audit_log

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | — | `9i0j...` |
| actor | VARCHAR | `String` | 100 | NN | — | JWT subject, or `system` | `customer:b3f1...` |
| action | VARCHAR | `String` | 50 | NN | — | e.g. `TRANSFER_COMPLETED` | `TRANSFER_COMPLETED` |
| entity_type | VARCHAR | `String` | 30 | NN | — | e.g. `TRANSFER` | `TRANSFER` |
| entity_id | UUID | `UUID` | — | NN | — | — | `2b3c...` |
| details | JSONB | `String`/`JsonNode` | — | NULL | — | Extra context, **no secrets/PII beyond what the actor already sees** | `{"amount":"500.00"}` |
| correlation_id | VARCHAR | `String` | 64 | NN | — | — | `corr-9f31...` |
| created_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | — |
| event_id | UUID | `UUID` | — | NULL | — | **Added, merged from `processed_event` (Day-2 review):** set only on a Kafka consumer dedup row; same id as `outbox_event.event_id`; NULL on every ordinary audit row | `6f7a...` |
| consumer | VARCHAR | `String` | 50 | NULL | — | **Added:** which consumer processed it (so two consumers of the same event dedup independently); NULL on every ordinary audit row | `notification-service` |

**Indexes:** `idx_audit_entity (entity_type, entity_id)`,
`uq_audit_event_consumer (event_id, consumer) WHERE event_id IS NOT NULL` — a **partial unique index**,
not a table-wide `PRIMARY KEY`, since it must apply only to the dedup rows and leave every ordinary audit
row (where `event_id` is NULL) unconstrained. This index is what makes
`INSERT ... ON CONFLICT (event_id, consumer) WHERE event_id IS NOT NULL DO NOTHING` behave exactly like
the old standalone `processed_event` table's composite primary key did.

---

## reconciliation_result (*added* table — reconciliation job output)

| Column | Type | Java type | Size | Null? | Default | Meaning | Example |
|---|---|---|---|---|---|---|---|
| id | UUID | `UUID` | — | NN, PK | `gen_random_uuid()` | — | `aj1k...` |
| wallet_id | UUID | `UUID` (FK → wallet.id) | — | NN | — | Wallet found mismatched | `7ac2...` |
| stored_balance | NUMERIC | `BigDecimal` | 19,2 | NN | — | `wallet.balance` at check time | `1000.00` |
| ledger_balance | NUMERIC | `BigDecimal` | 19,2 | NN | — | Sum derived from `ledger_entry` | `950.00` |
| detected_at | TIMESTAMPTZ | `Instant` | — | NN | `now()` | — | `2026-12-09T02:00:00Z` |
| resolved | BOOLEAN | `boolean` | — | NN | `false` | Whether an operator has investigated and closed it | `false` |

---

## Seed data (synthetic, local profile only — Day 3)

- 1 system customer + 1 system wallet (PHP, `is_system = true`).
- 5–10 synthetic customers with varied `status`/`kyc_status`, each with a PHP wallet and default limits.
- No real names, emails or phone numbers — generated with a faker-style pattern
  (`customer{n}@example.test`, `+91900000000{n}`).
