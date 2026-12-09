package com.walletforge.walletbackend.customer.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * JPA entity for the `customer` table (see V1__create_customer.sql).
 *
 * "JPA entity" means: this plain Java class is mapped, field by field, onto one row of the
 * `customer` table. Hibernate (the JPA implementation Spring Boot uses) reads the annotations
 * below to know which table, which column, which type.
 *
 * Deliberately has NO public setters for fields a caller shouldn't change directly (id, createdAt,
 * version). The only ways to change state are the named methods below (decideKyc). That's a
 * design choice, not a JPA requirement: putting business rules here, instead of letting any code
 * anywhere poke at the fields, is what "domain ... business rules live here" means in
 * docs/04-folder-structure.md.
 */
@Entity                 // tells Hibernate "this class maps to a database table"
@Table(name = "customer") // ...specifically, the table named "customer"
public class Customer {

    @Id // marks this field as the table's PRIMARY KEY
    // GenerationType.UUID = Hibernate itself generates a random UUID in Java, before the INSERT
    // is even sent. (The alternative would be letting Postgres's own DEFAULT gen_random_uuid()
    // generate it — see V1's column default — but then Hibernate wouldn't know the id until it
    // re-read the row, which is extra work we don't need.)
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // nullable = false means "NOT NULL" in the generated validation; length = 150 must match the
    // VARCHAR(150) in V1__create_customer.sql, or Hibernate's startup check (ddl-auto: validate
    // in application.yml) will fail on purpose — that's our safety net against the Java code and
    // the real schema drifting apart.
    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(nullable = false, length = 254, unique = true)
    private String email;

    @Column(nullable = false, length = 20, unique = true)
    private String phone;

    // @Enumerated(EnumType.STRING) stores the enum's NAME ("ACTIVE") in the column, not its
    // ordinal position (0, 1, 2...). STRING is slower by a few bytes but far safer: if someone
    // reorders the enum constants later, ordinal storage would silently reinterpret old rows as
    // the wrong status. Never use EnumType.ORDINAL for anything persisted.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CustomerStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "kyc_status", nullable = false, length = 20)
    private KycStatus kycStatus;

    // @Version = JPA's optimistic locking column. Hibernate reads this number, and when it later
    // UPDATEs the row it adds "AND version = <the number it read>" and sets it to +1. If someone
    // else updated the row in between, zero rows match, and Hibernate throws
    // OptimisticLockException instead of silently overwriting their change. We don't have two
    // requests racing on one customer row yet in Day 3 — this is here because the column exists in
    // the schema and because wallet/transfer code later in the project depends on the same pattern.
    @Version
    @Column(nullable = false)
    private long version;

    // @CreationTimestamp / @UpdateTimestamp = Hibernate fills these in automatically (on INSERT,
    // and on every UPDATE) — we never set them ourselves in Java.
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false) // updatable=false: never touched again after insert
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    // JPA/Hibernate needs a no-argument constructor to build the object before filling in fields
    // via reflection when it loads a row from the database. "protected" (not public) stops
    // application code from accidentally calling `new Customer()` and getting a half-built,
    // invalid customer with every field null.
    protected Customer() {
    }

    // This is the constructor application code actually uses (see CustomerService.createCustomer).
    // A brand-new customer always starts ACTIVE + PENDING — this mirrors V1's column DEFAULTs, but
    // we set it explicitly here too so the rule is visible in Java, not hidden in SQL.
    public Customer(String fullName, String email, String phone, String createdBy) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.status = CustomerStatus.ACTIVE;
        this.kycStatus = KycStatus.PENDING;
        this.createdBy = createdBy;
        this.updatedBy = createdBy; // whoever created the row is also, at this instant, who last touched it
    }

    /**
     * The only way kycStatus is allowed to change (the simulated KYC decision, LLD §2).
     * Notice this is a behaviour method, not a setter — it also records who made the decision,
     * which a plain {@code setKycStatus(...)} could never be trusted to always do.
     */
    public void decideKyc(KycStatus newStatus, String decidedBy) {
        this.kycStatus = newStatus;
        this.updatedBy = decidedBy;
    }

    /**
     * ACTIVE + VERIFIED (LLD §2). Only an eligible customer may later open a wallet. This is a
     * plain computed method, not a stored column — there is nothing to keep in sync, it is always
     * recalculated from the two fields that matter.
     */
    public boolean isEligible() {
        return status == CustomerStatus.ACTIVE && kycStatus == KycStatus.VERIFIED;
    }

    // Getters only (no setters) below — read access is fine for anyone, write access is not.
    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public CustomerStatus getStatus() {
        return status;
    }

    public KycStatus getKycStatus() {
        return kycStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
