-- One row per customer-visible transfer; wraps the balanced transaction (V5/V6) with the fields the
-- API returns (source/destination, status, failure reason, reversal link). amount/currency are
-- denormalized from transaction for cheap reads (see docs/database/erd.md).
CREATE TABLE transfer (
    id                        UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    transaction_id            UUID          NOT NULL REFERENCES transaction (id),
    source_wallet_id          UUID          NOT NULL REFERENCES wallet (id),
    destination_wallet_id     UUID          NOT NULL REFERENCES wallet (id),
    amount                    NUMERIC(19,2) NOT NULL,
    currency                  CHAR(3)       NOT NULL,
    status                    VARCHAR(20)   NOT NULL DEFAULT 'INITIATED',
    failure_code              VARCHAR(50),
    reversal_of_transfer_id   UUID          REFERENCES transfer (id),
    version                   BIGINT        NOT NULL DEFAULT 0,
    created_at                TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at                TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT uq_transfer_transaction UNIQUE (transaction_id),
    CONSTRAINT uq_transfer_reversal_of UNIQUE (reversal_of_transfer_id),
    CONSTRAINT chk_transfer_source_ne_destination CHECK (source_wallet_id <> destination_wallet_id),
    CONSTRAINT chk_transfer_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_transfer_status CHECK (status IN ('INITIATED', 'COMPLETED', 'FAILED', 'REVERSED'))
);

CREATE INDEX idx_transfer_source_created ON transfer (source_wallet_id, created_at DESC);
CREATE INDEX idx_transfer_destination_created ON transfer (destination_wallet_id, created_at DESC);
