package com.example.smarthire.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * One structured log line per request: method, path, status, duration and a
 * correlation id that is also returned to the caller in {@code X-Request-Id}.
 *
 * <p>Deliberately logs metadata only — never headers, never bodies. The
 * {@code Authorization} header carries a bearer token and a body carries a
 * password, so neither may reach a log file. The health endpoint is excluded
 * because a probe every few seconds would drown the useful lines.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = firstNonBlank(request.getHeader("X-Request-Id"), UUID.randomUUID().toString());
        response.setHeader("X-Request-Id", requestId);

        long startedAt = System.currentTimeMillis();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - startedAt;
            logLine(request, response.getStatus(), duration, requestId);
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/health") || path.startsWith("/actuator");
    }

    private void logLine(HttpServletRequest request, int status, long durationMs, String requestId) {
        String message = "request method={} path={} status={} durationMs={} requestId={}";
        if (status >= 500) {
            log.error(message, request.getMethod(), request.getRequestURI(), status, durationMs, requestId);
        } else if (status >= 400) {
            log.warn(message, request.getMethod(), request.getRequestURI(), status, durationMs, requestId);
        } else {
            log.info(message, request.getMethod(), request.getRequestURI(), status, durationMs, requestId);
        }
    }

    /**
     * A client-supplied id is echoed back and written to the log, so it is
     * accepted only when it looks like an id: anything else (newlines,
     * control characters, absurd lengths) would be log forging.
     */
    private String firstNonBlank(String first, String fallback) {
        if (first == null || first.isBlank() || first.length() > 64 || !first.matches("[A-Za-z0-9._-]+")) {
            return fallback;
        }
        return first;
    }
}
