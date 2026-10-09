package com.example.smarthire.config;

import com.example.smarthire.exception.ApiErrorCode;
import com.example.smarthire.exception.ProblemDetails;
import com.example.smarthire.util.FixedWindowRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Throttles the endpoints an attacker (or a broken client) would hammer:
 * credential submission, job application, and job search.
 *
 * <p>Runs ahead of the security filter chain so a flood is rejected before
 * any token is parsed, and answers with the same RFC 7807 body every other
 * error uses — plus {@code Retry-After}, so an honest client knows when to
 * come back.</p>
 *
 * <p>Identity is the client address. Behind a proxy all callers share the
 * proxy's address, which is why {@code rate-limit.use-forwarded-for} exists
 * and stays <b>off</b> until a proxy that overwrites the header is in front
 * of the API.</p>
 */
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;
    /**
     * Owned rather than injected: this class is a servlet {@code Filter}, so
     * it is picked up by {@code @WebMvcTest} slices, where a separately
     * scanned {@code @Component} limiter would not exist and would fail the
     * context. Keeping the counter here also makes the filter self-contained —
     * one instance, one window set, no hidden global state.
     */
    private final FixedWindowRateLimiter limiter = new FixedWindowRateLimiter();

    public RateLimitFilter(RateLimitProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** Exposed so tests can assert on and clear the counters. */
    FixedWindowRateLimiter limiter() {
        return limiter;
    }

    /** Which bucket a request belongs to, or {@code null} when unrated. */
    private record Bucket(String name, int limit) {
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Bucket bucket = properties.isEnabled() ? bucketFor(request) : null;
        if (bucket == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long now = System.currentTimeMillis();
        String key = bucket.name() + "|" + clientKey(request);
        if (limiter.tryAcquire(key, bucket.limit(), now)) {
            filterChain.doFilter(request, response);
            return;
        }

        long retryAfterMs = limiter.retryAfterMillis(key, now, FixedWindowRateLimiter.WINDOW_MS);
        long seconds = Math.max(1, (retryAfterMs + 999) / 1000);

        ProblemDetail problem = ProblemDetails.body(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too many requests. Please wait a moment and try again.",
                ApiErrorCode.RATE_LIMITED);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/problem+json");
        response.setHeader("Retry-After", String.valueOf(seconds));
        response.getWriter().write(objectMapper.writeValueAsString(ProblemDetails.flatten(problem)));
    }

    private Bucket bucketFor(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        if ("POST".equals(method)) {
            if (path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/register")) {
                return new Bucket("auth", properties.getAuthPerMinute());
            }
            if (path.startsWith("/api/v1/applications/apply/")) {
                return new Bucket("apply", properties.getApplyPerMinute());
            }
        }
        if ("GET".equals(method)
                && (path.equals("/api/v1/jobs") || path.startsWith("/api/v1/jobs/search"))) {
            return new Bucket("search", properties.getSearchPerMinute());
        }
        return null;
    }

    /**
     * {@code X-Forwarded-For} only when explicitly trusted; it is a
     * client-controlled header otherwise, which would make the limiter
     * trivially bypassable.
     */
    private String clientKey(HttpServletRequest request) {
        if (properties.isUseForwardedFor()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
            }
        }
        return request.getRemoteAddr();
    }
}
