# Redis Cache Design

## Digital Wallet and Fund Transfer Backend

**Day:** 2 · Built in Phase 4 (Day 9). The assignment is explicit: Redis must have a **justified**
use, and must **never** be the record of a financial ledger (section 2.6). Both use cases below are
justified — each caches something *derivable from PostgreSQL*, never the only copy of anything.

## Use case 1 — Balance view cache-aside (primary use case)

**Business reason:** `GET /wallets/{id}/balance` is, realistically, the single most frequently called
endpoint (every screen a wallet app shows starts with the balance). Reading it straight from Postgres on
every call is correct but adds avoidable load for data that only changes when *this* wallet transacts.

**Source of truth:** `wallet.balance` in PostgreSQL. Redis holds a **copy**, never the only copy.

**Flow (cache-aside, not write-through):**
```mermaid
sequenceDiagram
    participant C as Client
    participant API as BalanceController
    participant R as Redis
    participant DB as PostgreSQL

    C->>API: GET /wallets/{id}/balance
    API->>R: GET wallet:balance:{walletId}
    alt cache hit
        R-->>API: cached balance
    else cache miss
        API->>DB: SELECT balance FROM wallet WHERE id = ...
        DB-->>API: balance
        API->>R: SET wallet:balance:{walletId} value EX 30
    end
    API-->>C: balance
```

- **Key:** `wallet:balance:{walletId}` → value: JSON `{"balance":"1500.00","currency":"PHP","status":"ACTIVE","asOf":"..."}`.
- **TTL:** 30 seconds. Short enough that even a missed invalidation self-heals quickly; long enough to
  absorb a burst of balance checks after one transfer.
- **Invalidation:** every write that changes a wallet's balance (top-up confirm, transfer debit/credit,
  reversal) **deletes** `wallet:balance:{walletId}` for every wallet it touched, in the same application
  method right after the DB transaction commits (not inside it — a cache operation failing must never
  roll back a financial transaction).
- **Redis down / cache miss storm:** every request simply falls back to PostgreSQL (the `else` branch
  above). The balance endpoint keeps working, just slower — it never returns stale or wrong data because
  we never *serve* a value without either a cache hit or a direct DB read.
- **Stale data:** bounded by the 30s TTL plus explicit invalidation; acceptable because the balance shown
  is informational between transactions — every transfer itself always reads the authoritative row
  under a lock (never the cache) before moving money.
- **Cache stampede:** if the TTL expires on a hot wallet under heavy read load, many requests could miss
  at once and hit Postgres together. Mitigation: a short per-key "re-fetch in progress" lock
  (`SET NX EX 5` on `wallet:balance:{walletId}:lock`) so only one request repopulates the cache while
  others wait briefly or read the (slightly) stale value — implemented in Phase 4 if load testing
  (Phase 6) shows it's needed; documented here either way, as required.
- **Hot keys:** a small number of frequently-transacted wallets (e.g. demo/test accounts) will dominate
  reads; the stampede lock above also protects against a hot key overwhelming Postgres specifically.

## Use case 2 — Rate limiting on the transfer endpoint (secondary, covers the security lab)

**Business reason:** `POST /api/v1/transfers` is the most sensitive endpoint (it moves money); the
security lab (assignment §4.4) asks for rate limiting or abuse protection on a sensitive endpoint.

**Source of truth:** none needed — this is inherently transient, which is exactly why Redis (not
Postgres) is the right store for it.

**Flow:** fixed-window counter per customer:
```
key = "ratelimit:transfer:{customerId}:{currentMinuteBucket}"
INCR key
if result == 1: EXPIRE key 60
if result > 30: reject with 429 TOO_MANY_REQUESTS
```
- **Key naming:** `ratelimit:transfer:{customerId}:{yyyyMMddHHmm}` — one key per customer per minute.
- **TTL:** 60 seconds (the key expires on its own; no cleanup job needed).
- **Limit:** 30 transfer attempts/minute/customer as a starting point (tunable; this is an abuse guard,
  not the business daily limit, which lives in Postgres as described in the LLD).
- **Redis down:** fail **open** for rate limiting specifically (log a warning, let the request through) —
  unlike the balance cache, there's no DB fallback for a counter, and failing closed would turn a cache
  outage into a full outage of the most important endpoint. This trade-off is intentional and documented
  so it can be challenged in review.

## What we are *not* doing with Redis

- **Not** storing the ledger, wallet balance as the only copy, idempotency records, or outbox events in
  Redis — all of those need durable, transactional storage, which is PostgreSQL's job.
- **Not** using Redis Streams/Pub-Sub as a replacement for Kafka — Kafka is the durable event log; Redis
  here is purely a cache and a counter store.

## Key naming convention

`{domain}:{entity}:{id}[:{sub-key}]` — e.g. `wallet:balance:7ac2...`, `ratelimit:transfer:b3f1...:202612080914`.
Lowercase, colon-separated, no PII in the key itself (ids only).
