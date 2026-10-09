package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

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
 *   "message": "...",                // extension (== detail)
 *   "success": false,                // extension
 *   "code": "NOT_OWNER"              // extension
 * }
 * </pre>
 *
 * <p>{@code message} duplicates {@code detail} deliberately: it is an RFC 7807
 * extension retained so existing clients that read {@code data.message} keep
 * working unchanged. {@code code} is additive — clients that ignore it are
 * unaffected; clients that need to branch on the failure type read it instead
 * of parsing prose. See {@code docs/API-CONTRACT.md}.</p>
 */
public final class ProblemDetails {

    private ProblemDetails() {
    }

    public static ResponseEntity<ProblemDetail> of(HttpStatus status, String message) {
        return of(status, message, null, defaultCode(status));
    }

    public static ResponseEntity<ProblemDetail> of(HttpStatus status, String message, String instance) {
        return of(status, message, instance, defaultCode(status));
    }

    public static ResponseEntity<ProblemDetail> of(HttpStatus status, String message, ApiErrorCode code) {
        return of(status, message, null, code == null ? defaultCode(status) : code);
    }

    public static ResponseEntity<ProblemDetail> of(HttpStatus status,
                                                   String message,
                                                   String instance,
                                                   ApiErrorCode code) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body(status, message, instance, code));
    }

    /**
     * The response body on its own — used by code that runs outside the MVC
     * pipeline (the rate-limit filter, the security entry point) and therefore
     * never reaches {@code @RestControllerAdvice}.
     */
    public static ProblemDetail body(HttpStatus status, String message, ApiErrorCode code) {
        return body(status, message, null, code);
    }

    /**
     * A {@link ProblemDetail} flattened into the JSON object emitted by every
     * non-MVC error path.
     *
     * <p>Three writers are outside the advice — the security entry point, the
     * access-denied handler and the rate-limit filter — and each used to
     * assemble its own field list, which is how the 401/403 bodies ended up
     * missing the {@code code} extension everything else carries. One method,
     * one field order, no drift between writers.</p>
     *
     * <p>Order mirrors what Spring's own {@code ProblemDetail} mixin produces
     * for the advice responses, so a client cannot tell which writer ran.</p>
     */
    public static Map<String, Object> flatten(ProblemDetail detail) {
        Map<String, Object> properties = detail.getProperties() == null
                ? Map.of()
                : detail.getProperties();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", String.valueOf(detail.getType()));
        payload.put("title", detail.getTitle());
        payload.put("status", detail.getStatus());
        payload.put("detail", detail.getDetail());
        payload.put("instance", detail.getInstance() != null
                ? detail.getInstance()
                : properties.get("instance"));
        payload.put("timestamp", properties.get("timestamp"));
        payload.put("error", properties.get("error"));
        payload.put("message", properties.get("message"));
        payload.put("success", properties.get("success"));
        payload.put("code", properties.get("code"));
        return payload;
    }

    private static ProblemDetail body(HttpStatus status,
                                      String message,
                                      String instance,
                                      ApiErrorCode code) {
        ProblemDetail detail = ProblemDetail.forStatus(status);
        detail.setType(URI.create("about:blank"));
        detail.setTitle(status.getReasonPhrase());
        detail.setDetail(message);
        setInstance(detail, instance);
        detail.setProperty("timestamp", Instant.now().toString());
        detail.setProperty("error", status.getReasonPhrase());
        detail.setProperty("message", message);
        detail.setProperty("success", false);
        detail.setProperty("code", (code == null ? defaultCode(status) : code).name());

        return detail;
    }

    /** The generic code implied by a status, when no business code applies. */
    public static ApiErrorCode defaultCode(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> ApiErrorCode.VALIDATION_ERROR;
            case UNAUTHORIZED -> ApiErrorCode.UNAUTHORIZED;
            case FORBIDDEN -> ApiErrorCode.FORBIDDEN;
            case NOT_FOUND -> ApiErrorCode.NOT_FOUND;
            case CONFLICT -> ApiErrorCode.CONFLICT;
            case METHOD_NOT_ALLOWED -> ApiErrorCode.METHOD_NOT_ALLOWED;
            case TOO_MANY_REQUESTS -> ApiErrorCode.RATE_LIMITED;
            case UNSUPPORTED_MEDIA_TYPE -> ApiErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> status.is5xxServerError() ? ApiErrorCode.INTERNAL_ERROR
                    : ApiErrorCode.VALIDATION_ERROR;
        };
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
