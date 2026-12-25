package com.fincore.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Highest-precedence servlet filter that attaches a Correlation ID to every request and response.
 *
 * <p><b>Previous Flow:</b> Automatically registered by Spring Boot in the Servlet filter chain
 * at {@link Ordered#HIGHEST_PRECEDENCE}, so it runs before Spring Security filters,
 * {@code DispatcherServlet}, interceptors, and controllers.
 *
 * <p><b>Current Responsibility:</b> Extends {@link OncePerRequestFilter} to guarantee it executes
 * exactly once per HTTP request. Reuses a valid incoming {@code X-Correlation-ID} header (up to
 * 64 chars) or generates a random UUID, stores it in SLF4J {@link MDC} under
 * {@code "correlationId"} so all logs for that request can be traced together, echoes it on the
 * response header, and removes it in a {@code finally} block to prevent thread-pool bleed.
 *
 * <p><b>Next Flow:</b> Invokes {@code filterChain.doFilter(request, response)} to pass the request
 * down to Spring Security's filter chain ({@code SecurityConfig}) and {@code DispatcherServlet}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Correlation-ID";
    public static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String incoming = request.getHeader(HEADER_NAME);
        String correlationId = (incoming != null && !incoming.isBlank() && incoming.length() <= 64)
                ? incoming.trim()
                : UUID.randomUUID().toString();

        MDC.put(MDC_KEY, correlationId);
        response.setHeader(HEADER_NAME, correlationId);

        // Always clear MDC after the request completes because servlet container threads are reused.
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
