package com.walletforge.walletbackend.wallet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * JPA entity for the `wallet` table (see V2__create_wallet.sql). Same shape of design as
 * {@code Customer}: no public setters, state only changes through named methods that carry the
 * actual business rule (docs/design/low-level-design.md §3).
 *
 * {@code customerId} is a plain UUID, not a JPA {@code @ManyToOne} to the `customer` module's
 * entity — same module-boundary reasoning as {@code WalletLimit.walletId}
 * (docs/04-folder-structure.md).
 *
 * {@code @Version} mirrors the schema's optimistic-locking column, same as {@code Customer}. It is
 * NOT what keeps concurrent top-ups/transfers safe, though — that's the pessimistic
 * {@code SELECT ... FOR UPDATE} in {@code WalletRepository.lockForUpdate} (LLD §4/§5). The version
 * column is a second, independent safety net for any future update path that loads a wallet
 * outside that locked flow (e.g. an admin freezing it).
 */
@Entity
@Table(name = "wallet")
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3, columnDefinition = "char(3)")
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WalletStatus status;

    @Column(nullable = false)
    private BigDecimal balance;

    @Column(name = "is_system", nullable = false)
    private boolean isSystem;

    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Wallet() {
    }

    // A brand-new customer wallet always starts ACTIVE, 0.00 balance, never the system wallet —
    // mirrors V2's column DEFAULTs, set explicitly here too so the rule is visible in Java.
    public Wallet(UUID customerId, String currency) {
        this.customerId = customerId;
        this.currency = currency;
        this.status = WalletStatus.ACTIVE;
        this.balance = new BigDecimal("0.00");
        this.isSystem = false;
    }

    /**
     * Only ever called on the system wallet today (top-up's "money in from outside" leg) — the
     * system wallet is the one row the schema allows to go negative (V2's
     * {@code chk_wallet_balance_non_negative}), so there is nothing to guard here yet. A
     * non-system debit path (transfer, Day 5) will need its own INSUFFICIENT_FUNDS check — adding
     * that guard now, before transfer exists to exercise it, would be guessing at a rule we
     * haven't built yet.
     */
    public void debit(BigDecimal amount) {
        this.balance = this.balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        this.balance = this.balance.add(amount);
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getCurrency() {
        return currency;
    }

    public WalletStatus getStatus() {
        return status;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public boolean isSystem() {
        return isSystem;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
