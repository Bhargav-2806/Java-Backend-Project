package com.walletforge.walletbackend.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * A "filter" runs before (and after) every request reaches any controller — it's the servlet
 * container's own request-pipeline concept, older than Spring itself. This one:
 * - picks up the caller's {@code X-Correlation-Id} header if present, otherwise generates one;
 * - puts it in the logging MDC, so every log line for this request carries it
 *   ({@code logging.pattern.level} in application.yml prints it);
 * - echoes it back on the response header, so a client (or Postman) can show it to a user who
 *   needs to report a problem;
 * - clears the MDC afterwards so it never leaks onto a later request handled by the same thread
 *   (the server reuses a small pool of threads across many requests — without this cleanup, a
 *   later request on the same thread could log with the WRONG correlation id).
 *
 * This is what lets one id trace a request across logs, the error response body (see
 * GlobalExceptionHandler) and, from Phase 4 onward, the Kafka events it produces.
 */
@Component // makes Spring create and manage one instance of this filter automatically
@Order(Ordered.HIGHEST_PRECEDENCE) // run this before any other filter, so the id is set as early as possible
public class CorrelationIdFilter extends OncePerRequestFilter {
    // OncePerRequestFilter (a Spring base class) guarantees doFilterInternal runs exactly once per
    // request even if the servlet container would otherwise call a filter more than once
    // internally (it can, for certain forward/include scenarios) — we don't want two ids generated.

    public static final String HEADER_NAME = "X-Correlation-Id";
    // "MDC" = Mapped Diagnostic Context: a per-thread key-value map that the logging library reads
    // automatically when formatting a log line. This constant is the key we use in it.
    public static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String correlationId = request.getHeader(HEADER_NAME);
        if (correlationId == null || correlationId.isBlank()) {
            // No id supplied by the caller (the normal case from Postman/a browser) -> make one up.
            correlationId = "corr-" + UUID.randomUUID();
        }

        MDC.put(MDC_KEY, correlationId); // from here on, every log line on this thread includes it
        response.setHeader(HEADER_NAME, correlationId); // caller can read it back from the response
        try {
            // Hand off to the rest of the filter chain (and eventually the controller). This line
            // is where "the rest of the request" actually happens — everything before it is setup,
            // everything in `finally` below is cleanup.
            filterChain.doFilter(request, response);
        } finally {
            // Always clean up, even if the controller threw an exception — otherwise this thread
            // would carry a stale correlation id into whatever unrelated request it handles next.
            MDC.remove(MDC_KEY);
        }
    }
}
