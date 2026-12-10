package com.walletforge.walletbackend.ledger.api;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * `POST /api/v1/wallets/{walletId}/top-ups` request body (docs/api/api-contract.md §4).
 *
 * Deliberately no {@code @Positive}/{@code @Digits} here: error-codes.md gives "amount <= 0 or
 * more than 2 decimal places" its own errorCode, {@code INVALID_AMOUNT}, distinct from
 * {@code VALIDATION_FAILED}. A Bean Validation annotation would fail with the wrong code — that
 * check belongs to {@link com.walletforge.walletbackend.shared.money.Money}'s compact constructor
 * instead (docs/design/low-level-design.md §1), which TopUpService calls.
 */
public record TopUpRequest(@NotNull BigDecimal amount) {
}
