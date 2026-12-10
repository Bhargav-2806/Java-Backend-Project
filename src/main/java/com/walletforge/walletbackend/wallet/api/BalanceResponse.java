package com.walletforge.walletbackend.wallet.api;

import com.walletforge.walletbackend.wallet.domain.Wallet;
import com.walletforge.walletbackend.wallet.domain.WalletStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Response shape for `GET /api/v1/wallets/{walletId}/balance` (docs/api/api-contract.md §3).
 * {@code asOf} is the instant this response was built, not a stored column — this endpoint reads
 * the authoritative row fresh every call; the Redis cache-aside layer mentioned in the contract is
 * Day 9.
 */
public record BalanceResponse(
        UUID walletId,
        String currency,
        String balance,
        WalletStatus status,
        Instant asOf) {

    public static BalanceResponse from(Wallet wallet) {
        return new BalanceResponse(
                wallet.getId(),
                wallet.getCurrency(),
                wallet.getBalance().toPlainString(),
                wallet.getStatus(),
                Instant.now());
    }
}
