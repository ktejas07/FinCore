package com.fincore.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory per-instance IP rate limiter for sensitive auth endpoints.
 * Replace backing store with Redis when scaling to multiple application instances.
 *
 * <p><b>Previous Flow:</b> Registered by {@code WebConfig#addInterceptors} and invoked by Spring
 * MVC's {@code DispatcherServlet} before controllers handling {@code /api/auth/**},
 * {@code /api/customers/register}, profile email/mobile changes, and {@code /api/otp/**}.
 *
 * <p><b>Current Responsibility:</b> Uses a thread-safe {@link ConcurrentHashMap} keyed by
 * {@code clientIP + "|" + requestURI} with a 60-second fixed window (10 req/min default,
 * 6 req/min for stricter OTP/register/reset paths) to slow brute-force and spam attacks.
 * Periodically prunes expired entries every 1000 requests to bound heap growth.
 *
 * <p><b>Next Flow:</b> Returns {@code true} to let {@code DispatcherServlet} invoke the target
 * controller, or short-circuits with HTTP {@code 429 Too Many Requests}, a {@code Retry-After}
 * header, and a JSON body matching {@code ApiErrorResponse}.
 */
@Component
public class LoginRateLimitInterceptor implements HandlerInterceptor {

    private static final int DEFAULT_MAX_REQUESTS = 10;
    private static final int STRICT_MAX_REQUESTS = 6;
    private static final long WINDOW_MILLIS = 60_000;

    private final ConcurrentHashMap<String, Window> requestCounts = new ConcurrentHashMap<>();
    private final AtomicLong requestCounter = new AtomicLong();

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) throws IOException {

        String path = request.getRequestURI();
        int maxRequests = isStrictPath(path) ? STRICT_MAX_REQUESTS : DEFAULT_MAX_REQUESTS;
        String key = request.getRemoteAddr() + "|" + path;
        long currentTime = System.currentTimeMillis();

        // Atomic map compute updates or resets the 60-second fixed window per IP + path without races.
        Window window = requestCounts.compute(key, (k, existing) -> {
            if (existing == null || currentTime - existing.startTime >= WINDOW_MILLIS) {
                return new Window(currentTime, 1);
            }
            return new Window(existing.startTime, existing.count + 1);
        });

        // Opportunistically evict expired windows every 1,000 requests to prevent unbounded memory use.
        if (requestCounter.incrementAndGet() % 1000 == 0) {
            requestCounts.entrySet().removeIf(entry ->
                    currentTime - entry.getValue().startTime >= WINDOW_MILLIS
            );
        }

        // Write a 429 response matching ApiErrorResponse because interceptors bypass @RestControllerAdvice.
        if (window.count > maxRequests) {
            long retryAfterSeconds = Math.max(1, (WINDOW_MILLIS - (currentTime - window.startTime)) / 1000);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));

            String body = String.format(
                    "{\"timestamp\":\"%s\",\"status\":429,\"error\":\"Too Many Requests\"," +
                    "\"message\":\"Too many requests. Please wait %d seconds and try again.\"," +
                    "\"path\":\"%s\",\"validationErrors\":{}}",
                    LocalDateTime.now(),
                    retryAfterSeconds,
                    escapeJson(path)
            );
            response.getWriter().write(body);
            return false;
        }

        return true;
    }

    // Applies the stricter 6 req/min cap to endpoints that send emails/SMS or create accounts.
    private boolean isStrictPath(String path) {
        return path.equals("/api/customers/register")
                || path.equals("/api/auth/forgot-password")
                || path.equals("/api/auth/resend-verification")
                || path.equals("/api/auth/login/otp/send")
                || path.endsWith("/send")
                || path.endsWith("/send-otp");
    }

    private String escapeJson(String input) {
        return input == null ? "" : input.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record Window(long startTime, int count) {}
}
