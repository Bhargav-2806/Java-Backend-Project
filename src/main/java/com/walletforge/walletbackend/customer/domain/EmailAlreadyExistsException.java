package com.walletforge.walletbackend.customer.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 409 EMAIL_ALREADY_EXISTS, thrown by `POST /api/v1/customers`.
 * Thrown by CustomerService.createCustomer, caught by GlobalExceptionHandler's ApiException
 * handler — this class itself never touches HTTP at all, it just carries the status/code/message
 * that handler needs.
 */
public class EmailAlreadyExistsException extends ApiException {

    public EmailAlreadyExistsException(String email) {
        // super(...) must be the first line of any constructor that calls a parent constructor —
        // here it passes the fixed status/errorCode for this specific error up to ApiException.
        super(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS",
                "A customer with email '%s' already exists.".formatted(email));
    }
}
