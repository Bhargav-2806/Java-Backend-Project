-- "transaction" is a valid PostgreSQL identifier (not a reserved word) — kept as-is per the Day-2
-- design review (docs/design/backlog.md), not renamed to wallet_transaction.
-- One row per business operation (top-up, transfer, reversal); the balanced debit/credit pair that
-- actually moves money lives in ledger_entry (V6), grouped by transaction_id.
CREATE TABLE transaction (
    id              UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    type            VARCHAR(20)   NOT NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    amount          NUMERIC(19,2) NOT NULL,
    currency        CHAR(3)       NOT NULL,
    correlation_id  VARCHAR(64)   NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT chk_transaction_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_transaction_type CHECK (type IN ('TOP_UP', 'TRANSFER', 'REVERSAL')),
    CONSTRAINT chk_transaction_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

-- Serves the reconciliation job's scan (docs/design/redis-design.md / reconciliation job, Phase 5).
CREATE INDEX idx_transaction_status_type ON transaction (status, type);
