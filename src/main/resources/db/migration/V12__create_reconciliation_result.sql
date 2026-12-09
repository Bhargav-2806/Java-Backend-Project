-- Output of the reconciliation job (Phase 5): flags a wallet whose stored balance disagrees with
-- the balance derived by summing its ledger_entry rows. Not in the original table list — added
-- during Day-1 design because the job needs somewhere to record what it found.
CREATE TABLE reconciliation_result (
    id               UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    wallet_id        UUID          NOT NULL REFERENCES wallet (id),
    stored_balance   NUMERIC(19,2) NOT NULL,
    ledger_balance   NUMERIC(19,2) NOT NULL,
    detected_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    resolved         BOOLEAN       NOT NULL DEFAULT false
);
