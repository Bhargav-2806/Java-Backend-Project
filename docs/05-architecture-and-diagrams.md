# 05 · Architecture and Diagrams

These are the **first-draft** diagrams. In week 1 we refine them together into the final design pack
(`docs/design/`, `docs/database/`). Each diagram has a short explanation underneath; read the
explanation first, then the diagram.

> The diagrams use Mermaid. They render automatically on GitHub. Locally, use IntelliJ's Markdown
> preview (enable Mermaid in *Settings → Languages & Frameworks → Markdown*) or VS Code's
> "Markdown Preview Mermaid Support" extension.

---

## 1. System architecture (local development)

**In words:** One Spring Boot application (a *modular monolith*) holds five business modules.
PostgreSQL is the **source of truth** for everything, including the ledger. Kafka carries domain events
*out* of the main flow (to notifications and anyone else interested). Redis only caches data that can be
rebuilt from PostgreSQL. Keycloak issues the JWTs that the app validates. A simulated provider stands in
for a real bank/card when topping up.

```mermaid
flowchart LR
    client["Postman / cURL<br/>(Customer, Operations, Admin)"]
    idp["Keycloak<br/>(OAuth2 / JWT issuer)"]

    subgraph app["Wallet Backend (Spring Boot, Java 21)"]
        direction TB
        web["REST API /api/v1<br/>JWT validation, correlation id,<br/>validation, error handler"]
        cust[Customer module]
        wal[Wallet module]
        led[Ledger / Transfer module]
        lim[Limit module]
        noti[Notification module]
        outpub["Outbox publisher<br/>(scheduled)"]
        recon["Reconciliation job<br/>(scheduled)"]
        web --> cust & wal & led
        led --> wal
        led --> lim
    end

    pg[("PostgreSQL<br/>source of truth")]
    redis[("Redis<br/>balance cache,<br/>rate limit")]
    kafka{{"Kafka<br/>wallet.events<br/>transfer.events<br/>*.dlt"}}
    prov["Simulated funding provider<br/>(timeouts, errors)"]

    client -- "1. get token" --> idp
    client -- "2. HTTPS + Bearer JWT" --> web
    web -. "fetch signing keys (JWKS)" .-> idp
    cust & wal & led & lim & noti --> pg
    wal <--> redis
    led -- "top-up funding call<br/>(timeout, retry, circuit breaker)" --> prov
    outpub -- "read pending outbox rows" --> pg
    outpub -- publish --> kafka
    kafka -- consume --> noti
    recon -- "compare balance vs ledger" --> pg
```

---

## 2. Module dependencies

**In words:** Arrows show "who calls whom". `ledger` is the heart: during a transfer it asks `wallet` to
lock and update balances and asks `limit` to consume the daily limit, all inside one database
transaction. `notification` has **no** arrow into the other modules; it only listens to Kafka. That's
why it could become its own microservice later without changing the others.

```mermaid
flowchart TD
    customer[customer]
    wallet[wallet]
    ledger["ledger / transfer"]
    limit[limit]
    notification[notification]
    shared["shared<br/>(errors, idempotency, outbox,<br/>security, audit, money)"]

    wallet --> customer
    ledger --> wallet
    ledger --> limit
    ledger -. "events via outbox → Kafka" .-> notification
    wallet -. "events via outbox → Kafka" .-> notification
    customer --> shared
    wallet --> shared
    ledger --> shared
    limit --> shared
    notification --> shared
```

---

## 3. ERD (first draft)

**In words:**
- A **customer** owns one or more **wallets** (one per currency).
- Each wallet has one **wallet_limit** (its limit settings) and one **daily_limit_usage** row per day
  (a new day means a new row, which is how limits "reset" without a cron job).
- A **transaction** is any money movement (`TOP_UP`, `TRANSFER`, `REVERSAL`). It owns **two or more
  ledger_entry** rows whose debits equal their credits.
- A **transfer** holds the transfer-specific details (from, to, status) and points to its transaction.
  A reversal is a *new* transfer that points back at the original via `reversal_of_transfer_id`.
- **ledger_entry** rows are immutable: insert only, never update or delete.
- **idempotency_record**, **outbox_event** and **audit_log** support correctness and traceability —
  `audit_log` also carries the Kafka consumer inbox/dedup rows (merged in on Day-2 review; see the study
  note).
- A special **system wallet** (owned by a system customer) is the other side of every top-up, so even
  top-ups are balanced double entries.

Tables marked *(added)* are extra tables beyond the assignment's baseline list, which it allows.

```mermaid
erDiagram
    customer ||--o{ wallet : "owns"
    customer ||--o{ notification : "receives"
    wallet ||--|| wallet_limit : "has settings"
    wallet ||--o{ daily_limit_usage : "uses per day"
    wallet ||--o{ reconciliation_result : "flags drift"
    wallet ||--o{ ledger_entry : "is posted to"
    transaction ||--|{ ledger_entry : "is made of (>=2, balanced)"
    transaction ||--o| transfer : "details of"
    wallet ||--o{ transfer : "source"
    wallet ||--o{ transfer : "destination"
    transfer |o--o| transfer : "reversal_of"

    customer {
        uuid id PK
        varchar full_name
        varchar email UK
        varchar phone UK
        varchar status "ACTIVE|SUSPENDED|CLOSED"
        varchar kyc_status "PENDING|VERIFIED|REJECTED"
        bigint version
        timestamptz created_at
        timestamptz updated_at
        varchar created_by
        varchar updated_by
    }
    wallet {
        uuid id PK
        uuid customer_id FK
        char currency "PHP; UK(customer_id,currency)"
        varchar status "ACTIVE|FROZEN|CLOSED"
        numeric balance "19,2 CHECK >= 0"
        boolean is_system "true for funding wallet"
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
    wallet_limit {
        uuid id PK
        uuid wallet_id FK "UK"
        numeric per_txn_limit "19,2"
        numeric daily_limit "19,2"
        timestamptz updated_at
        varchar updated_by
    }
    daily_limit_usage {
        uuid wallet_id PK, FK
        date usage_date PK "Asia/Kolkata business day"
        numeric used_amount "19,2 CHECK >= 0"
        timestamptz updated_at
    }
    transaction {
        uuid id PK
        varchar type "TOP_UP|TRANSFER|REVERSAL"
        varchar status "PENDING|COMPLETED|FAILED"
        numeric amount "19,2 CHECK > 0"
        char currency
        varchar correlation_id
        timestamptz created_at
    }
    ledger_entry {
        uuid id PK
        uuid transaction_id FK
        uuid wallet_id FK
        varchar direction "DEBIT|CREDIT"
        numeric amount "19,2 CHECK > 0"
        char currency
        numeric balance_after "19,2"
        timestamptz created_at "insert-only table"
    }
    transfer {
        uuid id PK
        uuid transaction_id FK "UK"
        uuid source_wallet_id FK
        uuid destination_wallet_id FK "CHECK <> source"
        numeric amount "19,2 CHECK > 0"
        char currency
        varchar status "INITIATED|COMPLETED|FAILED|REVERSED"
        varchar failure_code
        uuid reversal_of_transfer_id FK "UK, nullable"
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
    idempotency_record {
        uuid id PK
        uuid customer_id "UK(customer_id, idem_key)"
        varchar idem_key
        varchar request_hash "SHA-256 of body"
        varchar status "IN_PROGRESS|COMPLETED|FAILED"
        int response_status
        jsonb response_body
        uuid resource_id
        timestamptz created_at
        timestamptz expires_at
    }
    outbox_event {
        uuid event_id PK
        varchar aggregate_type
        uuid aggregate_id "Kafka key"
        varchar event_type
        int schema_version
        jsonb payload
        varchar correlation_id
        varchar status "PENDING|SENT|FAILED"
        int attempts
        timestamptz created_at
        timestamptz sent_at
    }
    notification {
        uuid id PK
        uuid customer_id FK
        uuid source_event_id UK
        varchar type
        varchar message
        varchar status "CREATED|SENT"
        timestamptz created_at
    }
    audit_log {
        uuid id PK
        varchar actor
        varchar action
        varchar entity_type
        uuid entity_id
        jsonb details "no secrets / PII"
        varchar correlation_id
        timestamptz created_at
        uuid event_id "nullable; inbox dedup row only (added)"
        varchar consumer "nullable; inbox dedup row only (added)"
    }
    reconciliation_result {
        uuid id PK
        uuid wallet_id FK
        numeric stored_balance "19,2"
        numeric ledger_balance "19,2"
        timestamptz detected_at
        boolean resolved "default false (added)"
    }
```

> Note: `transaction` is used here as the assignment names it; `queries-and-locking.md` already writes
> its SQL against `wallet_transaction` instead — **not yet decided which name we keep, see the
> Day-2 design review study note.** `reconciliation_result` (added) stores mismatches found by the
> reconciliation job and is now drawn above.

---

## 4. Transfer sequence (ledger-first, happy path)

**In words:** The transfer runs in **two short database transactions**:

- **Tx 1** saves the idempotency record and the transfer as `INITIATED` (so there's an authoritative
  record even if something fails next).
- **Tx 2** does the money movement atomically: lock both wallets in a fixed order, check status and
  limits, write the **debit and credit ledger entries**, update both balances, mark the transfer
  `COMPLETED`, and write the outbox events. Only after Tx 2 commits do we answer `201 COMPLETED`.

If anything in Tx 2 fails, the database rolls back *both* sides, so there is never "debited but not
credited". A third small transaction then marks the transfer `FAILED` and stores the error response.

```mermaid
sequenceDiagram
    autonumber
    actor C as Customer (Postman)
    participant API as TransferController
    participant IDS as IdempotencyService
    participant TS as TransferService
    participant LIM as LimitService
    participant DB as PostgreSQL
    participant OP as Outbox publisher
    participant K as Kafka

    C->>API: POST /api/v1/transfers<br/>Authorization: Bearer JWT<br/>Idempotency-Key: k-123
    API->>API: validate JWT, body (@Valid),<br/>caller owns source wallet?
    API->>IDS: begin(k-123, hash(body))
    IDS->>DB: INSERT idempotency_record (IN_PROGRESS)<br/>[unique(customer, key)]
    Note over IDS,DB: same key + same hash already COMPLETED → return stored response<br/>same key + different hash → 422<br/>still IN_PROGRESS → 409

    rect rgb(235, 245, 255)
    Note over TS,DB: Tx 1
    TS->>DB: INSERT transfer (INITIATED) + outbox TransferInitiated
    end

    rect rgb(235, 255, 235)
    Note over TS,DB: Tx 2 — all or nothing
    TS->>DB: SELECT wallets WHERE id IN (src,dst)<br/>ORDER BY id FOR UPDATE
    TS->>TS: both ACTIVE? same currency?<br/>amount <= per-txn limit? balance >= amount?
    TS->>LIM: consume(src, today, amount)
    LIM->>DB: UPSERT daily_limit_usage<br/>SET used = used + amt WHERE used + amt <= daily_limit
    TS->>DB: INSERT transaction (TRANSFER)
    TS->>DB: INSERT ledger_entry DEBIT src<br/>UPDATE wallet src balance - amt
    TS->>DB: INSERT ledger_entry CREDIT dst<br/>UPDATE wallet dst balance + amt
    TS->>DB: UPDATE transfer → COMPLETED
    TS->>DB: INSERT outbox: TransferDebited,<br/>TransferCredited, TransferCompleted
    end

    TS->>IDS: complete(k-123, 201, response)
    IDS->>DB: UPDATE idempotency_record (COMPLETED, response)
    API-->>C: 201 Created {transferId, status: COMPLETED}

    loop every few seconds
        OP->>DB: SELECT PENDING outbox rows<br/>FOR UPDATE SKIP LOCKED
        OP->>K: publish (key = aggregateId)
        OP->>DB: mark SENT
    end
```

---

## 5. Transfer state machine

**In words:** A transfer can only move forward along these arrows. `COMPLETED` is reached only from
`INITIATED` after both ledger entries commit. `REVERSED` is reached only through a reversal, which
itself is a new transfer in the opposite direction.

```mermaid
stateDiagram-v2
    [*] --> INITIATED: request accepted (Tx 1)
    INITIATED --> COMPLETED: debit + credit committed (Tx 2)
    INITIATED --> FAILED: validation / limit / insufficient funds / error (Tx 2 rolled back)
    COMPLETED --> REVERSED: reversal transfer completed
    FAILED --> [*]
    REVERSED --> [*]
    COMPLETED --> [*]
```

---

## 6. Top-up with a simulated provider (week 5 resilience)

**In words:** The provider call happens **outside** the database transaction (you can't roll back an
HTTP call). If the provider times out, we don't guess; the top-up stays `PENDING` and a recovery job
asks the provider later. We never credit the wallet until the provider has confirmed.

```mermaid
sequenceDiagram
    autonumber
    actor C as Customer
    participant API as TopUpController
    participant S as TopUpService
    participant P as Funding provider (simulated)
    participant DB as PostgreSQL

    C->>API: POST /api/v1/wallets/{id}/top-ups (Idempotency-Key)
    API->>S: topUp(cmd)
    S->>DB: Tx A: INSERT transaction TOP_UP (PENDING)
    S->>P: charge(amount) [timeout 2s, retry w/ backoff, circuit breaker]
    alt provider confirms
        S->>DB: Tx B: DEBIT system wallet, CREDIT customer wallet,<br/>status COMPLETED, outbox FundsAdded
        API-->>C: 201 COMPLETED
    else provider declines
        S->>DB: status FAILED
        API-->>C: 422 TOPUP_DECLINED
    else timeout / circuit open
        S->>DB: status stays PENDING
        API-->>C: 202 Accepted {status: PENDING}
        Note over S,P: recovery job re-checks with provider later
    end
```

---

## 7. Outbox and inbox (no lost events, no duplicate effects)

**In words:** We never call Kafka inside a DB transaction. Instead we write an `outbox_event` row in the
**same** transaction as the business change. A publisher sends it later; if it crashes after sending but
before marking `SENT`, the event is sent again (at-least-once). The consumer stores each `eventId` in
`audit_log` (as an `event_id` + `consumer` dedup row) in the same transaction as its own work, so a duplicate is detected and skipped.

```mermaid
sequenceDiagram
    autonumber
    participant TS as TransferService
    participant DB as PostgreSQL
    participant OP as Outbox publisher
    participant K as Kafka (transfer.events)
    participant NC as Notification consumer
    participant DLT as transfer.events.dlt

    TS->>DB: one Tx: business rows + outbox_event (PENDING)
    OP->>DB: fetch PENDING (SKIP LOCKED)
    OP->>K: send(key=transferId, event)
    K-->>OP: ack
    OP->>DB: mark SENT
    K->>NC: deliver event (maybe twice!)
    NC->>DB: one Tx: INSERT audit_log dedup row(eventId, consumer)<br/>+ INSERT notification
    alt (eventId, consumer) already in audit_log
        NC->>NC: duplicate → skip, commit offset
    end
    alt processing keeps failing (e.g. 3 attempts with backoff)
        NC->>DLT: send to dead-letter topic
        Note over DLT: replay runbook: inspect, fix, re-publish
    end
```

---

## 8. Reversal

**In words:** A reversal never edits the original entries. It creates a **new** transfer from the
original destination back to the original source, with its own balanced ledger entries. The original is
marked `REVERSED` in the same transaction. A unique constraint on `reversal_of_transfer_id` makes a
double reversal impossible even under concurrency. If the destination has already spent the money,
the reversal fails cleanly with `INSUFFICIENT_FUNDS` (no negative balances, ever).

```mermaid
sequenceDiagram
    autonumber
    actor O as Operations user
    participant API as TransferController
    participant TS as TransferService
    participant DB as PostgreSQL

    O->>API: POST /api/v1/transfers/{id}/reverse (Idempotency-Key)
    API->>TS: reverse(id)
    TS->>DB: lock original transfer + both wallets (ordered)
    TS->>TS: original COMPLETED? not already reversed?<br/>original destination has enough balance?
    TS->>DB: INSERT reversal transfer (reversal_of = id)<br/>DEBIT original dst, CREDIT original src
    TS->>DB: UPDATE original → REVERSED<br/>outbox TransferReversed
    API-->>O: 201 {reversalTransferId, status: COMPLETED}
```

---

## 9. Reconciliation job

**In words:** Every night (and on demand), the job recomputes each wallet's balance from the ledger and
compares it with `wallet.balance`. It also checks that every completed transaction's debits equal its
credits. Any difference is saved to `reconciliation_result` and logged as an alert.

```sql
-- ledger-derived balance per wallet vs stored balance
SELECT w.id,
       w.balance                                             AS stored_balance,
       COALESCE(SUM(CASE WHEN le.direction = 'CREDIT' THEN le.amount
                         ELSE -le.amount END), 0)            AS ledger_balance
FROM wallet w
LEFT JOIN ledger_entry le ON le.wallet_id = w.id
WHERE w.is_system = false
GROUP BY w.id, w.balance
HAVING w.balance <> COALESCE(SUM(CASE WHEN le.direction = 'CREDIT' THEN le.amount
                                      ELSE -le.amount END), 0);
```

---

## Key design decisions (to defend in the demo)

| Decision | Choice | Why |
|----------|--------|-----|
| Architecture | Modular monolith | Ledger, wallet and limit must change atomically in one DB transaction; splitting them would force sagas for no benefit. Notification is decoupled via Kafka. |
| Locking for balances | **Pessimistic** (`SELECT … FOR UPDATE`, ordered by wallet id) | Wallets are hot, contended rows; optimistic locking would cause many retries under 20+ concurrent debits. Fixed order prevents deadlocks. Optimistic `@Version` kept on customer, wallet (status transitions only, never balance) and transfer for low-contention edits. |
| Last line of defence | DB `CHECK (balance >= 0)` | Even a code bug can't produce a negative balance. |
| Daily limit | Atomic conditional UPSERT on `daily_limit_usage` in the same Tx | No read-then-write race; a new day is a new row (reset policy). |
| Money | `BigDecimal`, `NUMERIC(19,2)`, scale 2, `RoundingMode.HALF_EVEN`, amounts must already have ≤ 2 decimals | No floating-point errors; reject rather than silently round customer input. |
| Isolation | READ COMMITTED + explicit row locks | Simple, predictable, Postgres default; locks give us the guarantees we need. |
| Events | Transactional outbox + inbox dedup rows in `audit_log` | Solves the dual-write problem; at-least-once delivery with idempotent consumers. |
| Kafka key | `transferId` for transfer events, `walletId` for wallet events | All events of one aggregate land on one partition, so they stay in order. |
| Redis | Cache-aside for balance view (short TTL, evict on every write); rate limit counters | Postgres stays the source of truth; Redis outage → read from DB. |
