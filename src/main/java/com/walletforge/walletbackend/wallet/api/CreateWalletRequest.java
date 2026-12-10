package com.walletforge.walletbackend.wallet.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

/**
 * `POST /api/v1/wallets` request body (docs/api/api-contract.md §2).
 *
 * The documented body is just {@code {"currency": "PHP"}} — the caller is meant to be identified
 * from the JWT subject, which doesn't exist until Day 6. Until then, {@code customerId} is a
 * temporary required field here (the same kind of placeholder as the KYC endpoint's explicit
 * {@code {customerId}} path variable, or CustomerService's {@code SELF_REGISTRATION} constant) —
 * added to api-contract.md as a "Day 4 addition", to be removed once security reads it from the
 * token instead.
 */
public record CreateWalletRequest(
        @NotNull UUID customerId,

        @NotNull
        @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter ISO 4217 currency code, e.g. PHP")
        String currency) {
}
