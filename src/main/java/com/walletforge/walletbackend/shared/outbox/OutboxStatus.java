package com.walletforge.walletbackend.shared.outbox;

/** Mirrors the `chk_outbox_event_status` constraint in V9__create_outbox_event.sql. */
public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
