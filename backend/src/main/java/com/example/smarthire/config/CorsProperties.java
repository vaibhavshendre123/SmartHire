package com.example.smarthire.config;

import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Typed, validated CORS configuration.
 *
 * <p>Previously the allow-list was read straight from {@code System.getenv}
 * inside a {@code @Bean} method, which made it untestable, invisible to the
 * type system, and impossible to fail fast on. Binding it here means a missing
 * or empty allow-list fails startup instead of silently defaulting to
 * {@code localhost}.</p>
 *
 * <p>Bound from {@code cors.allowed-origins}, which is normally supplied via
 * the {@code CORS_ALLOWED_ORIGINS} environment variable as a comma-separated
 * list.</p>
 */
@ConfigurationProperties(prefix = "cors")
@Validated
public class CorsProperties {

    /**
     * Exact origins allowed to call the API with credentials, e.g.
     * {@code http://localhost:5173,https://app.example.com}.
     *
     * <p>A wildcard is deliberately not expressible here: credentialed CORS
     * cannot use {@code *}, and accepting any origin would let any website
     * act on behalf of a logged-in user.</p>
     */
    @NotEmpty(message = "cors.allowed-origins must list at least one origin")
    private List<String> allowedOrigins = List.of();

    private List<String> allowedMethods = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");

    private List<String> allowedHeaders = List.of("Authorization", "Content-Type", "X-XSRF-TOKEN", "X-Request-Id");

    private long maxAge = 3600L;

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public List<String> getAllowedMethods() {
        return allowedMethods;
    }

    public void setAllowedMethods(List<String> allowedMethods) {
        this.allowedMethods = allowedMethods;
    }

    public List<String> getAllowedHeaders() {
        return allowedHeaders;
    }

    public void setAllowedHeaders(List<String> allowedHeaders) {
        this.allowedHeaders = allowedHeaders;
    }

    public long getMaxAge() {
        return maxAge;
    }

    public void setMaxAge(long maxAge) {
        this.maxAge = maxAge;
    }
}
