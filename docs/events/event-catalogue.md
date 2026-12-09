# Kafka Event Catalogue

## Digital Wallet and Fund Transfer Backend

**Day:** 2 · Built in Phase 4 (Days 8–9), designed now so the outbox writes match these schemas from Day
3 onward. Full consumer behaviour (retry/DLQ/replay) is detailed here; the actual code comes in Phase 4.

## Envelope (every event shares this shape)

```json
{
  "eventId": "6f7a1234-....",
  "eventType": "TransferCompleted",
  "aggregateType": "TRANSFER",
  "aggregateId": "2b3c5678-....",
  "eventTime": "2026-12-08T09:14:00Z",
  "schemaVersion": 1,
  "correlationId": "corr-9f31c2a4",
  "payload": { }
}
```

| Field | Meaning |
|---|---|
| `eventId` | Unique id of this event (= `outbox_event.event_id`); the inbox dedup key |
| `eventType` | One of the 8 names below |
| `aggregateType` | `WALLET` or `TRANSFER` |
| `aggregateId` | Also the **Kafka partition key** — guarantees all events for one wallet/transfer land on one partition and stay in order |
| `eventTime` | When the business event happened (not when it was published) |
| `schemaVersion` | Bumped on any breaking payload change |
| `correlationId` | Carried from the originating HTTP request |
| `payload` | Event-specific fields, below |

## Topics

| Topic | Carries | Partitions (local) |
|---|---|---|
| `wallet.events` | `WalletCreated`, `FundsAdded` | 3 |
| `transfer.events` | `TransferInitiated`, `TransferDebited`, `TransferCredited`, `TransferCompleted`, `TransferFailed`, `TransferReversed` | 3 |
| `wallet.events.dlt` / `transfer.events.dlt` | Dead-letter topics for the above | 1 |

## Events

| Event | Topic | Key | Producer | Payload (beyond the envelope) |
|---|---|---|---|---|
| `WalletCreated` | wallet.events | `walletId` | Wallet module, on wallet creation | `walletId, customerId, currency` |
| `FundsAdded` | wallet.events | `walletId` | Ledger module, after a confirmed top-up | `walletId, transactionId, amount, currency, newBalance` |
| `TransferInitiated` | transfer.events | `transferId` | Ledger module, on the pre-transaction (§4 of LLD) | `transferId, sourceWalletId, destinationWalletId, amount, currency` |
| `TransferDebited` | transfer.events | `transferId` | Ledger module, inside the main transfer transaction | `transferId, sourceWalletId, amount, currency, ledgerEntryId` |
| `TransferCredited` | transfer.events | `transferId` | Ledger module, same transaction as above | `transferId, destinationWalletId, amount, currency, ledgerEntryId` |
| `TransferCompleted` | transfer.events | `transferId` | Ledger module, same transaction | `transferId, sourceWalletId, destinationWalletId, amount, currency` |
| `TransferFailed` | transfer.events | `transferId` | Ledger module, on rollback | `transferId, failureCode` |
| `TransferReversed` | transfer.events | `transferId` | Ledger module, on reversal | `transferId, reversalTransferId` |

Consumers: **Notification module** consumes all 8 (creates a `notification` row for the customer-facing
ones: `WalletCreated`, `FundsAdded`, `TransferCompleted`, `TransferFailed`, `TransferReversed`). The
intra-transfer events (`TransferInitiated/Debited/Credited`) exist mainly for traceability/audit
tooling and future consumers (e.g. a risk-scoring service), not for customer notifications.

## Producer behaviour

- Never published directly inside the business transaction. Written to `outbox_event` in the **same**
  transaction as the business change (see `05-architecture-and-diagrams.md` §7), then sent by a
  scheduled outbox publisher (polls every few seconds, `SELECT ... FOR UPDATE SKIP LOCKED`).
- Key = `aggregateId` so Kafka guarantees ordering *within* one wallet's or one transfer's events — we
  never need ordering *across* different wallets/transfers.
- At-least-once delivery: the publisher marks a row `SENT` only after the broker acks it; if the
  publisher crashes between sending and marking, the row is retried and may be sent twice. This is why
  every consumer must be idempotent (see inbox, below) — **at-least-once delivery plus an idempotent
  consumer is how we get an effectively-exactly-once business outcome**, since Kafka itself cannot
  guarantee exactly-once business effects across a producer, broker and consumer written in plain Java.

## Consumer behaviour

- Consumer group `notification-service`. For each record: `INSERT INTO audit_log (..., event_id,
  consumer) VALUES (..., :eventId, :consumer) ON CONFLICT (event_id, consumer) WHERE event_id IS NOT NULL
  DO NOTHING`; if 0 rows affected, it's a duplicate — log and commit the offset without reprocessing.
  (Day-2 review: the inbox dedup check was merged from a standalone `processed_event` table into
  `audit_log`'s `event_id`/`consumer` columns, backed by a partial unique index.)
- If not a duplicate: in the **same transaction** as that `audit_log` dedup insert, create the
  `notification` row. A crash between them is impossible because they're one transaction.
- **Retry:** on a transient failure (e.g. DB momentarily unavailable), Spring Kafka retries the same
  record up to 3 times with exponential backoff.
- **Dead-letter topic:** after retries are exhausted, the record is published to `<topic>.dlt` with
  headers recording the exception type/message and attempt count — this is a "poison message": one that
  can never be processed successfully (e.g. malformed payload), so endless retry would only block the
  partition for every message behind it.
- **Replay runbook** (full version in `docs/ops/`, Phase 8): an operator inspects the DLT in Kafka UI,
  fixes the root cause (data or code), and republishes the message to the original topic — never
  silently drops it.
- **Restart/reprocessing demo** (Phase 4): stop the consumer, produce several events, restart the
  consumer — it resumes from its last committed offset and processes exactly the backlog, no more, no
  less; then we replay one event manually and show the dedup row in `audit_log` prevents a duplicate notification.

## Payload minimization and retention

- Payloads never include a customer's email, phone or any secret — only ids and amounts needed by
  consumers. A consumer that needs the customer's name looks it up via the customer module.
- Topic retention: 7 days for `wallet.events`/`transfer.events` (ample for consumer catch-up and
  debugging); DLTs retained 30 days (time to investigate) with an operator alert.

## Why not exactly-once semantics (Kafka transactions)?

Kafka does support producer transactions ("exactly-once" within Kafka), but our dual-write problem is
between **Postgres and Kafka**, which no Kafka feature alone solves — the outbox pattern is the standard
fix for that specific boundary. We therefore rely on at-least-once delivery + idempotent consumers rather
than Kafka transactions, and explain this trade-off explicitly in the demo (assignment §10, Q7/Q8).
