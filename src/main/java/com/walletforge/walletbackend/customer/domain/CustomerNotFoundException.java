package com.walletforge.walletbackend.customer.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 404 CUSTOMER_NOT_FOUND, thrown by any customer lookup — currently just
 * CustomerService.decideKyc, which looks a customer up by id before changing their KYC status.
 */
public class CustomerNotFoundException extends ApiException {

    public CustomerNotFoundException(UUID customerId) {
        super(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND",
                "No customer found with id '%s'.".formatted(customerId));
    }
}
