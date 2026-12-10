package com.walletforge.walletbackend.wallet.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 403 KYC_NOT_VERIFIED — "customer KYC status isn't VERIFIED", thrown by
 * `POST /api/v1/wallets` (LLD §2 "only VERIFIED customers can create a wallet").
 */
public class KycNotVerifiedException extends ApiException {

    public KycNotVerifiedException(UUID customerId) {
        super(HttpStatus.FORBIDDEN, "KYC_NOT_VERIFIED",
                "Customer '%s' is not KYC VERIFIED.".formatted(customerId));
    }
}
