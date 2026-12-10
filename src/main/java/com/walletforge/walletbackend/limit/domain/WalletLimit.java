package com.walletforge.walletbackend.limit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * JPA entity for the `wallet_limit` table (see V3__create_wallet_limit.sql) — one row per wallet,
 * admin-configurable (docs/design/low-level-design.md §6). Day 4 only ever creates the default row
 * (at wallet-creation time); reading/consuming it against `daily_limit_usage` for a transfer is
 * Day 7's idempotency/limits lab.
 *
 * {@code walletId} is a plain UUID, not a JPA relationship to the `wallet` entity: the `limit`
 * module owns this table, `wallet` owns its own, and docs/04-folder-structure.md's module rule
 * ("a module may call another module only through its application service, never its repository
 * or entities") means this module shouldn't hold a live reference into another module's entity.
 */
@Entity
@Table(name = "wallet_limit")
public class WalletLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(name = "per_txn_limit", nullable = false)
    private BigDecimal perTxnLimit;

    @Column(name = "daily_limit", nullable = false)
    private BigDecimal dailyLimit;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    protected WalletLimit() {
    }

    // Mirrors V3's own column DEFAULTs (50000.00 / 200000.00 / 'system') — set explicitly here too,
    // same reasoning as Customer's constructor: the rule should be visible in Java, not hidden in SQL.
    public WalletLimit(UUID walletId) {
        this.walletId = walletId;
        this.perTxnLimit = new BigDecimal("50000.00");
        this.dailyLimit = new BigDecimal("200000.00");
        this.updatedBy = "system";
    }

    public UUID getId() {
        return id;
    }

    public UUID getWalletId() {
        return walletId;
    }

    public BigDecimal getPerTxnLimit() {
        return perTxnLimit;
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }
}
