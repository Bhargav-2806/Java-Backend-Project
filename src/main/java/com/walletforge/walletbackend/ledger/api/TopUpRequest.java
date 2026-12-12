package com.walletforge.walletbackend.ledger.api;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * `POST /api/v1/wallets/top-ups` request body (docs/api/api-contract.md §4). `walletId` is read
 * from the body by request, rather than the URL path.
 *
 * Deliberately no {@code @Positive}/{@code @Digits} on {@code amount}: error-codes.md gives
 * "amount <= 0 or more than 2 decimal places" its own errorCode, {@code INVALID_AMOUNT}, distinct
 * from {@code VALIDATION_FAILED}. A Bean Validation annotation would fail with the wrong code —
 * that check belongs to {@link com.walletforge.walletbackend.shared.money.Money}'s compact
 * constructor instead (docs/design/low-level-design.md §1), which TopUpService calls.
 */
public record TopUpRequest(@NotNull UUID walletId, @NotNull BigDecimal amount) {
}
