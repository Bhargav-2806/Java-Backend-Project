package com.walletforge.walletbackend.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Base class for every exception that should turn into a specific, documented error response
 * instead of falling through to the generic 500 (see GlobalExceptionHandler). Each subclass picks
 * the HTTP status and the stable {@code errorCode} string from docs/api/error-codes.md — a client
 * is expected to branch on that code, never on the human-readable message.
 *
 * "abstract" means you can never do `new ApiException(...)` directly — only a subclass
 * (EmailAlreadyExistsException, CustomerNotFoundException, ...) can be constructed. That's
 * intentional: every exception that reaches a controller should say exactly what went wrong, with
 * its own name, not a generic "ApiException".
 *
 * Extends RuntimeException (not the checked Exception) so a method that throws one doesn't force
 * every caller up the chain to declare `throws ...` or wrap it in a try/catch — GlobalExceptionHandler
 * is the one place that needs to catch it, and @ExceptionHandler finds it regardless.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    protected ApiException(HttpStatus status, String errorCode, String message) {
        super(message); // RuntimeException stores `message`; getMessage() returns it later
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
