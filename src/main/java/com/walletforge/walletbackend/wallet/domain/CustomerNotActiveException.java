package com.walletforge.walletbackend.wallet.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 403 CUSTOMER_NOT_ACTIVE — "customer status isn't ACTIVE", thrown by
 * `POST /api/v1/wallets` (LLD §2 "only ACTIVE customers can create wallets or transact").
 */
public class CustomerNotActiveException extends ApiException {

    public CustomerNotActiveException(UUID customerId) {
        super(HttpStatus.FORBIDDEN, "CUSTOMER_NOT_ACTIVE",
                "Customer '%s' is not ACTIVE.".formatted(customerId));
    }
}
