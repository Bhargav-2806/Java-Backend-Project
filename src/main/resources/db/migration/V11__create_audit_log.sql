-- Every significant action (who did what, to what, when) for the ops/security trail.
-- event_id/consumer were merged in here from a separate "processed_event" table during the Day-2
-- design review (docs/design/backlog.md): they're set ONLY on a Kafka consumer dedup row (NULL on
-- every ordinary audit row), and the partial unique index below is what makes
-- INSERT ... ON CONFLICT (event_id, consumer) WHERE event_id IS NOT NULL DO NOTHING behave exactly
-- like the old table's composite primary key did — a plain UNIQUE/PK can't do this because
-- audit_log already has its own `id` primary key and most rows have a NULL event_id.
CREATE TABLE audit_log (
    id              UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    actor           VARCHAR(100) NOT NULL,
    action          VARCHAR(50)  NOT NULL,
    entity_type     VARCHAR(30)  NOT NULL,
    entity_id       UUID         NOT NULL,
    details         JSONB,
    correlation_id  VARCHAR(64)  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    event_id        UUID,
    consumer        VARCHAR(50)
);

CREATE INDEX idx_audit_entity ON audit_log (entity_type, entity_id);

CREATE UNIQUE INDEX uq_audit_event_consumer ON audit_log (event_id, consumer)
    WHERE event_id IS NOT NULL;
