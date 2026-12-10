package com.walletforge.walletbackend.wallet.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** docs/api/error-codes.md: 404 WALLET_NOT_FOUND, thrown by any wallet lookup. */
public class WalletNotFoundException extends ApiException {

    public WalletNotFoundException(UUID walletId) {
        super(HttpStatus.NOT_FOUND, "WALLET_NOT_FOUND",
                "No wallet found with id '%s'.".formatted(walletId));
    }
}
