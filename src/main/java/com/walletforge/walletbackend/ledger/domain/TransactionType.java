package com.walletforge.walletbackend.ledger.domain;

/** Mirrors the `chk_transaction_type` constraint in V5__create_transaction.sql. */
public enum TransactionType {
    TOP_UP,
    TRANSFER,
    REVERSAL
}
