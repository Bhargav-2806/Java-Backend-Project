-- Immutable: insert-only, never updated or deleted. This *is* the money-movement audit trail.
-- Rule enforced in code, not SQL (same reasoning as the balanced-ledger invariant generally):
-- for a given transaction_id, SUM(amount WHERE direction='DEBIT') = SUM(amount WHERE direction='CREDIT').
CREATE TABLE ledger_entry (
    id              UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    transaction_id  UUID          NOT NULL REFERENCES transaction (id),
    wallet_id       UUID          NOT NULL REFERENCES wallet (id),
    direction       VARCHAR(6)    NOT NULL,
    amount          NUMERIC(19,2) NOT NULL,
    currency        CHAR(3)       NOT NULL,
    balance_after   NUMERIC(19,2) NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT chk_ledger_entry_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_ledger_entry_direction CHECK (direction IN ('DEBIT', 'CREDIT'))
);

-- Statement/history: "show me this wallet's entries, newest first".
CREATE INDEX idx_ledger_wallet_created ON ledger_entry (wallet_id, created_at DESC);
-- Fetch both sides (debit + credit) of one transaction together.
CREATE INDEX idx_ledger_transaction ON ledger_entry (transaction_id);
