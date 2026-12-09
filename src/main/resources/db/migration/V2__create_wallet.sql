-- One wallet per (customer, currency). Exactly one is_system=true wallet per currency is the other
-- side of every top-up (see docs/database/erd.md) and is allowed to go negative: money flowing in
-- from "outside" has to come from somewhere in a balanced ledger, so the system wallet carries it.
CREATE TABLE wallet (
    id          UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    customer_id UUID          NOT NULL REFERENCES customer (id),
    currency    CHAR(3)       NOT NULL DEFAULT 'PHP',
    status      VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    balance     NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    is_system   BOOLEAN       NOT NULL DEFAULT false,
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT uq_wallet_customer_currency UNIQUE (customer_id, currency),
    CONSTRAINT chk_wallet_balance_non_negative CHECK (balance >= 0 OR is_system = true),
    CONSTRAINT chk_wallet_status CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED'))
);

CREATE INDEX idx_wallet_customer ON wallet (customer_id);

COMMENT ON COLUMN wallet.is_system IS
    'True only for the single reserved wallet per currency that is the other side of every top-up.';
