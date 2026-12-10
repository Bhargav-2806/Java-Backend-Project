package com.walletforge.walletbackend.ledger.api;

import com.walletforge.walletbackend.ledger.domain.Transaction;
import java.time.Instant;
import java.util.UUID;

/**
 * Response shape for `POST /api/v1/wallets/{walletId}/top-ups` (docs/api/api-contract.md §4),
 * the `201 Created` / provider-confirmed case. The `202 Accepted` / PENDING case doesn't exist yet
 * — see TopUpService's Javadoc for why.
 */
public record TopUpResponse(
        UUID transactionId,
        UUID walletId,
        String amount,
        String currency,
        String status,
        Instant createdAt) {

    public static TopUpResponse from(Transaction transaction, UUID walletId) {
        return new TopUpResponse(
                transaction.getId(),
                walletId,
                transaction.getAmount().toPlainString(),
                transaction.getCurrency(),
                transaction.getStatus().name(),
                transaction.getCreatedAt());
    }
}
