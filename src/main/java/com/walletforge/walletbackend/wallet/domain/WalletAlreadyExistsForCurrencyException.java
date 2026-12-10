package com.walletforge.walletbackend.wallet.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 409 WALLET_ALREADY_EXISTS_FOR_CURRENCY — the unique constraint on
 * `(customer_id, currency)` in V2__create_wallet.sql (LLD §3 "one wallet per currency").
 */
public class WalletAlreadyExistsForCurrencyException extends ApiException {

    public WalletAlreadyExistsForCurrencyException(UUID customerId, String currency) {
        super(HttpStatus.CONFLICT, "WALLET_ALREADY_EXISTS_FOR_CURRENCY",
                "Customer '%s' already has a %s wallet.".formatted(customerId, currency));
    }
}
