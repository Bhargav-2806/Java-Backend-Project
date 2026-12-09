package com.walletforge.walletbackend.shared.error;

import java.time.Instant;
import java.util.List;

/**
 * The one shape every error leaves the API in (docs/api/error-codes.md). {@code errorCode} is what
 * clients should branch on — never {@code message}, which is just for a human to read. Jackson
 * turns this record straight into the JSON you see in a Postman response — there's no separate
 * "serializer" class to write, a record's component names become the JSON field names automatically.
 */
public record ErrorResponse(
        Instant timestamp,
        String errorCode,
        String message,
        String path,         // the request path that failed, e.g. "/api/v1/customers"
        String correlationId,
        List<FieldErrorDetail> fieldErrors) {

    /**
     * Populated only for 400 VALIDATION_FAILED; empty (never null) for every other error. A
     * "nested record" — it only exists in the context of an ErrorResponse, so it lives inside it
     * instead of as its own top-level file.
     */
    public record FieldErrorDetail(String field, String message) {}
}
