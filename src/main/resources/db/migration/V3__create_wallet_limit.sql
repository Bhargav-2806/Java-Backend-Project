-- Per-wallet transfer limits (Admin-only to change). Kept separate from daily_limit_usage (V4):
-- the limit *value* changes over time, usage tracks consumption against whatever the limit was at
-- the moment, read fresh on each check (Day-2 design review decision, see docs/design/backlog.md).
CREATE TABLE wallet_limit (
    id             UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    wallet_id      UUID          NOT NULL REFERENCES wallet (id),
    per_txn_limit  NUMERIC(19,2) NOT NULL DEFAULT 50000.00,
    daily_limit    NUMERIC(19,2) NOT NULL DEFAULT 200000.00,
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_by     VARCHAR(100)  NOT NULL DEFAULT 'system',

    CONSTRAINT uq_wallet_limit_wallet UNIQUE (wallet_id),
    CONSTRAINT chk_wallet_limit_per_txn_positive CHECK (per_txn_limit > 0),
    CONSTRAINT chk_wallet_limit_daily_gte_per_txn CHECK (daily_limit >= per_txn_limit)
);
