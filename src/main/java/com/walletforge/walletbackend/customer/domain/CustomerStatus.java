package com.walletforge.walletbackend.customer.domain;

/** Mirrors the `chk_customer_status` constraint in V1__create_customer.sql. */
public enum CustomerStatus {
    ACTIVE,
    SUSPENDED,
    CLOSED
}
