package com.walletforge.walletbackend.wallet.domain;

/** Mirrors the `chk_wallet_status` constraint in V2__create_wallet.sql. */
public enum WalletStatus {
    ACTIVE,
    FROZEN,
    CLOSED
}
