package com.walletforge.walletbackend.shared.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * JPA entity for the `outbox_event` table (see V9__create_outbox_event.sql). Written in the SAME
 * database transaction as the business change it describes, so "did we save the change" and "did
 * we record the intent to publish it" can never disagree — that's the whole point of the outbox
 * pattern (docs/database/queries-and-locking.md, "why a DB transaction can't include the Kafka
 * publish").
 *
 * Day 4 only writes these rows. The scheduled publisher that reads PENDING rows and actually sends
 * them to Kafka (status -> SENT/FAILED, attempts, sent_at) is Day 8 (Phase 4) — see
 * docs/04-folder-structure.md's `shared/outbox/` entry. Until then a PENDING row here is simply
 * evidence the business event happened; nothing is consuming it yet.
 */
@Entity
@Table(name = "outbox_event")
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "aggregate_type", nullable = false, length = 30)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    // Hibernate 6's built-in JSON mapping (no extra library needed): a plain Java String here,
    // stored as the column's native `jsonb` type in Postgres. We build the payload as a JSON
    // string ourselves (see OutboxEvent.of(...)) rather than mapping a Java object, since nothing
    // reads this column back as an object yet — that lands with the Day 8 publisher.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "correlation_id", nullable = false, length = 64)
    private String correlationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(nullable = false)
    private int attempts;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected OutboxEvent() {
    }

    public OutboxEvent(String aggregateType, UUID aggregateId, String eventType, String payloadJson,
            String correlationId) {
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.schemaVersion = 1;
        this.payload = payloadJson;
        this.correlationId = correlationId;
        this.status = OutboxStatus.PENDING;
        this.attempts = 0;
    }

    public UUID getEventId() {
        return eventId;
    }

    public OutboxStatus getStatus() {
        return status;
    }
}
