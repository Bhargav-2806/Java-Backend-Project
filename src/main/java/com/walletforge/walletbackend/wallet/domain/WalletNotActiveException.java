package com.walletforge.walletbackend.wallet.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 422 WALLET_NOT_ACTIVE — a FROZEN or CLOSED wallet can still be viewed
 * (LLD §3) but never debited or credited. Thrown by top-up today; transfer will throw it too.
 */
public class WalletNotActiveException extends ApiException {

    public WalletNotActiveException(UUID walletId) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "WALLET_NOT_ACTIVE",
                "Wallet '%s' is not ACTIVE.".formatted(walletId));
    }
}
