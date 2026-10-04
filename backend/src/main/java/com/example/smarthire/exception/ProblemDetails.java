package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.time.Instant;

/**
 * Builds RFC 7807 {@link ProblemDetail} responses.
 *
 * <p>Every error leaving the API — whether it originated in a controller,
 * the service layer, or the security filter chain — goes through here, so a
 * client always sees the same shape:</p>
 *
 * <pre>
 * {
 *   "type": "about:blank",
 *   "title": "Forbidden",
 *   "status": 403,
 *   "detail": "This job does not belong to your account",
 *   "timestamp": "2026-10-04T...",   // extension
 *   "error": "Forbidden",            // extension
 *   "message": "This job does not belong to your account"  // extension
 * }
 * </pre>
 *
 * <p>{@code message} duplicates {@code detail} deliberately: it is an RFC 7807
 * extension retained so existing clients that read {@code data.message} keep
 * working unchanged. See the changelog in {@code docs/API-CONTRACT.md}.</p>
 */
public final class ProblemDetails {

    private ProblemDetails() {
    }

    public static ResponseEntity<ProblemDetail> of(HttpStatus status, String message) {
        return of(status, message, null);
    }

    public static ResponseEntity<ProblemDetail> of(HttpStatus status, String message, String instance) {
        ProblemDetail detail = ProblemDetail.forStatus(status);
        detail.setType(URI.create("about:blank"));
        detail.setTitle(status.getReasonPhrase());
        detail.setDetail(message);
        setInstance(detail, instance);
        detail.setProperty("timestamp", Instant.now().toString());
        detail.setProperty("error", status.getReasonPhrase());
        detail.setProperty("message", message);

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(detail);
    }

    /**
     * {@code instance} is a {@link URI}; a malformed path must not break the
     * error response it is attached to, so it is dropped instead.
     */
    private static void setInstance(ProblemDetail detail, String instance) {
        if (instance == null || instance.isBlank()) {
            return;
        }
        try {
            detail.setInstance(URI.create(instance));
        } catch (IllegalArgumentException ex) {
            // keep the response, just without an instance reference
        }
    }
}
