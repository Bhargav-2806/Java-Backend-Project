package com.walletforge.walletbackend.ledger.domain;

/** Mirrors the `chk_transaction_status` constraint in V5__create_transaction.sql. */
public enum TransactionStatus {
    PENDING,
    COMPLETED,
    FAILED
}
