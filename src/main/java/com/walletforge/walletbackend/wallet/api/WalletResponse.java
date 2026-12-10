package com.walletforge.walletbackend.wallet.api;

import com.walletforge.walletbackend.wallet.domain.Wallet;
import com.walletforge.walletbackend.wallet.domain.WalletStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Response shape for `POST /api/v1/wallets` (docs/api/api-contract.md §2). {@code balance} is a
 * String, not a BigDecimal/number — per the contract's header rule, "all money fields are strings
 * ... to avoid floating-point surprises in client libraries"; a BigDecimal field would serialize
 * as a bare JSON number instead.
 */
public record WalletResponse(
        UUID id,
        UUID customerId,
        String currency,
        WalletStatus status,
        String balance,
        Instant createdAt) {

    public static WalletResponse from(Wallet wallet) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getCustomerId(),
                wallet.getCurrency(),
                wallet.getStatus(),
                wallet.getBalance().toPlainString(),
                wallet.getCreatedAt());
    }
}
