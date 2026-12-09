-- Written by the notification consumer (Day 8) when it reacts to a Kafka event. source_event_id is
-- a second dedup safety net on top of the consumer's audit_log inbox check (V11).
CREATE TABLE notification (
    id                UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    customer_id       UUID         NOT NULL REFERENCES customer (id),
    source_event_id   UUID         NOT NULL,
    type              VARCHAR(50)  NOT NULL,
    message           VARCHAR(500) NOT NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'CREATED',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_notification_source_event UNIQUE (source_event_id),
    CONSTRAINT chk_notification_status CHECK (status IN ('CREATED', 'SENT'))
);
