package com.walletforge.walletbackend.shared.money;

import com.walletforge.walletbackend.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * docs/api/error-codes.md: 400 INVALID_AMOUNT — "amount is <= 0 or has more than 2 decimal
 * places". Thrown out of {@link Money}'s compact constructor, so an invalid amount can never even
 * be built (docs/design/low-level-design.md §1), by top-up and (later) transfer.
 */
public class InvalidAmountException extends ApiException {

    public InvalidAmountException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", message);
    }
}
