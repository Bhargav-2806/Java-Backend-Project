package com.walletforge.walletbackend.customer.domain;

import com.walletforge.walletbackend.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 409 PHONE_ALREADY_EXISTS, thrown by `POST /api/v1/customers`.
 * Same shape as EmailAlreadyExistsException — one small exception class per documented error code
 * keeps GlobalExceptionHandler generic (it only ever needs to read .getStatus()/.getErrorCode()).
 */
public class PhoneAlreadyExistsException extends ApiException {

    public PhoneAlreadyExistsException(String phone) {
        super(HttpStatus.CONFLICT, "PHONE_ALREADY_EXISTS",
                "A customer with phone '%s' already exists.".formatted(phone));
    }
}
