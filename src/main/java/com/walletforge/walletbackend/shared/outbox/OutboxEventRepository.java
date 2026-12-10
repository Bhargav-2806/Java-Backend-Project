package com.walletforge.walletbackend.shared.outbox;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

// Day 8 adds the publisher's own polling query here (`FOR UPDATE SKIP LOCKED` on PENDING rows,
// docs/database/queries-and-locking.md). For now this only needs the save(...) that
// JpaRepository already gives for free.
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
}
