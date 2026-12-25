
package com.fincore.common;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Standard immutable JSON error payload returned across all REST API failures.
 *
 * <p><b>Previous Flow:</b> Constructed inside {@link GlobalExceptionHandler} for controller/service
 * exceptions (and mirrored manually in JSON inside {@code LoginRateLimitInterceptor} for 429s).
 *
 * <p><b>Current Responsibility:</b> Uses a Java {@code record} to enforce a consistent error
 * contract ({@code timestamp}, HTTP {@code status}, {@code error} reason, user-facing
 * {@code message}, request {@code path}, and field-level {@code validationErrors} map) so the
 * React frontend can parse every API error the same way.
 *
 * <p><b>Next Flow:</b> Serialized to JSON in {@code ResponseEntity<ApiErrorResponse>} HTTP error
 * responses returned to clients.
 */
public record ApiErrorResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> validationErrors
) {
}
