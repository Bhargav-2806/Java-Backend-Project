-- One row per (customer, Idempotency-Key). Stores the request hash so a replay with a different
-- body is rejected (422), and the stored response so a replay with the same body gets the exact
-- original response back instead of re-executing the operation.
CREATE TABLE idempotency_record (
    id               UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    customer_id      UUID          NOT NULL REFERENCES customer (id),
    idem_key         VARCHAR(100)  NOT NULL,
    request_hash     VARCHAR(64)   NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'IN_PROGRESS',
    response_status  INT,
    response_body    JSONB,
    resource_id      UUID,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ   NOT NULL DEFAULT (now() + INTERVAL '24 hours'),

    CONSTRAINT uq_idempotency_customer_key UNIQUE (customer_id, idem_key),
    CONSTRAINT chk_idempotency_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED'))
);
