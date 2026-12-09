package com.walletforge.walletbackend.shared.error;

import com.walletforge.walletbackend.shared.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The single place that turns an exception into an HTTP response, so no controller ever builds an
 * error body by hand (docs/api/error-codes.md). Three cases, in order of how specific they are:
 * 1. Bean Validation failures (@Valid on a request body) -> 400 VALIDATION_FAILED + fieldErrors.
 * 2. Our own ApiException subclasses -> whatever status/errorCode they were built with.
 * 3. Anything else -> 500 INTERNAL_ERROR, with the real exception only in the server log (keyed by
 *    correlation id), never in the response — a response must never leak a stack trace or message
 *    from an exception we didn't anticipate.
 */
@RestControllerAdvice // like @ControllerAdvice, but every method's return value is written
                       // straight to the response body (same relationship as @RestController to
                       // @Controller). Spring finds this class automatically at startup — nothing
                       // else needs to register it — and routes a matching exception from ANY
                       // controller to the matching @ExceptionHandler method below.
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Spring throws MethodArgumentNotValidException itself when a @Valid-annotated argument fails
    // its Bean Validation constraints (see CreateCustomerRequest) — this method never has to be
    // called by our own code.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        // ex.getBindingResult() holds one FieldError per failed constraint (there can be several —
        // e.g. both fullName AND email invalid in the same request). We convert each into our own
        // small FieldErrorDetail record so the response shape stays exactly what error-codes.md
        // promises, independent of Spring's internal FieldError type.
        List<ErrorResponse.FieldErrorDetail> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ErrorResponse.FieldErrorDetail(fe.getField(), fe.getDefaultMessage()))
                .toList();
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                "One or more fields failed validation.", request, fieldErrors);
    }

    // Catches every exception WE throw on purpose (EmailAlreadyExistsException,
    // CustomerNotFoundException, ...) — each one already knows its own HTTP status and errorCode
    // (see ApiException), so this method just reads them back out.
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), request, List.of());
    }

    // The catch-all. Spring checks @ExceptionHandler methods from most specific exception type to
    // least specific, so this only runs when neither method above matched — i.e. something we did
    // NOT anticipate. We log the real exception (with its stack trace) so it can be debugged, but
    // the HTTP response itself never contains it — see docs/api/error-codes.md's rule: "no
    // response body ... ever contains a raw exception message, SQL text, stack trace".
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred. Quote the correlation id if you report this.",
                request, List.of());
    }

    // Shared by all three handlers above, so the response shape is assembled in exactly one place.
    private ResponseEntity<ErrorResponse> build(HttpStatus status, String errorCode, String message,
            HttpServletRequest request, List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        ErrorResponse body = new ErrorResponse(
                Instant.now(),
                errorCode,
                message,
                request.getRequestURI(),
                // Reads the correlation id that CorrelationIdFilter put into the MDC at the very
                // start of this request — this is how the error body, the server log line above,
                // and the X-Correlation-Id response header all end up with the same value.
                MDC.get(CorrelationIdFilter.MDC_KEY),
                fieldErrors);
        return ResponseEntity.status(status).body(body);
    }
}
