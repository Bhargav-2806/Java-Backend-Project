-- Transactional outbox (Day 8, Phase 4): the row is written in the SAME DB transaction as the
-- business change, so "did we save the change" and "did we record the event to publish" can never
-- disagree. A separate scheduled publisher reads PENDING rows and sends them to Kafka.
CREATE TABLE outbox_event (
    event_id         UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    aggregate_type   VARCHAR(30)   NOT NULL,
    aggregate_id     UUID          NOT NULL,
    event_type       VARCHAR(50)   NOT NULL,
    schema_version   INT           NOT NULL DEFAULT 1,
    payload          JSONB         NOT NULL,
    correlation_id   VARCHAR(64)   NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    attempts         INT           NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    sent_at          TIMESTAMPTZ,

    CONSTRAINT chk_outbox_event_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);

-- The publisher's polling query: "give me PENDING rows, oldest first".
CREATE INDEX idx_outbox_status_created ON outbox_event (status, created_at);
