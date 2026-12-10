package com.walletforge.walletbackend.ledger.domain;

/** Mirrors the `chk_ledger_entry_direction` constraint in V6__create_ledger_entry.sql. */
public enum LedgerDirection {
    DEBIT,
    CREDIT
}
