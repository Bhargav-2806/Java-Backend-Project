package com.walletforge.walletbackend.customer.domain;

/**
 * Mirrors the `chk_customer_kyc_status` constraint in V1__create_customer.sql. There is no real
 * document check in this project (docs/design/low-level-design.md §2) — an Operations/Admin-only
 * endpoint just flips this value, which is why we call it a "simulation".
 */
public enum KycStatus {
    PENDING,
    VERIFIED,
    REJECTED
}
