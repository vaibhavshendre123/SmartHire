package com.example.smarthire.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Converts every exception into a consistent JSON body:
 *
 * <pre>
 * { "timestamp", "status", "error", "message" }
 * </pre>
 *
 * Two hardening rules enforced here:
 * <ol>
 *   <li><b>No internal details escape.</b> Hibernate/SQL messages (constraint
 *       names, statement text) are replaced with a generic message and only
 *       logged server-side.</li>
 *   <li><b>Correct status codes.</b> conflicts are 409, authorization failures
 *       403, validation 400, everything unexpected 500 — not 400.</li>
 * </ol>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Matches messages that expose SQL, constraints or stack internals. */
    private static final String TECHNICAL_MARKER =
            "could not execute|SQL \\[|constraint \\[|Duplicate entry|insert into|Caused by|Exception";

    /* ------------------------------ Own exceptions ------------------------- */

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(NotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, Object>> handleForbidden(ForbiddenException ex) {
        return build(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(ConflictException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage());
    }

    /* ------------------------------ Spring Security ------------------------ */

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleAuthentication(AuthenticationException ex) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    /* ------------------------------ Bean validation ------------------------ */

    /**
     * Turn {@code @Valid} failures into a single readable message listing the
     * offending fields, e.g. "title: Job title is required, location: Location
     * is required".
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining(", "));

        if (message.isBlank()) {
            message = "Please check the information you entered and try again.";
        }
        return build(HttpStatus.BAD_REQUEST, message);
    }

    /* ------------------------------ Database ------------------------------- */

    /**
     * A unique-key violation means the caller tried to create something that
     * already exists — that is a 409, and the raw constraint text must not
     * reach the client.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Database constraint violated: {}", rootMessage(ex));
        return build(HttpStatus.CONFLICT,
                "The record already exists or conflicts with existing data");
    }

    /* ---------------------- Request parsing / binding ---------------------- */

    /**
     * A bad path/query parameter type (e.g. {@code status=BOGUS} for an enum,
     * or {@code id=abc} for a Long). The exception hierarchy roots at
     * RuntimeException, so without this handler it would fall through to the
     * catch-all and be reported as a 500.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {
        String name = ex.getName();
        Object value = ex.getValue();
        return build(HttpStatus.BAD_REQUEST,
                "Invalid value '" + value + "' for parameter '" + name + "'");
    }

    /** Body was not valid JSON, or did not bind to the expected DTO. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(
            HttpMessageNotReadableException ex) {
        log.warn("Unreadable request body: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST,
                "The request body is missing or malformed");
    }

    /** A required @RequestParam was not supplied. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(
            MissingServletRequestParameterException ex) {
        return build(HttpStatus.BAD_REQUEST,
                "Missing required parameter '" + ex.getParameterName() + "'");
    }

    /* ------------------------------ Catch-all ------------------------------ */

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, safeMessage(ex));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException ex) {
        // Anything unrecognised is a server fault, not a client error.
        log.error("Unhandled runtime exception", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on the server. Please try again shortly.");
    }

    /* ------------------------------ Helpers -------------------------------- */

    /** Never let an ORM/SQL message reach the client. */
    private String safeMessage(RuntimeException ex) {
        String message = ex.getMessage();
        if (message == null || message.matches(".*(" + TECHNICAL_MARKER + ").*")) {
            log.warn("Suppressed technical error message: {}", message);
            return "The request could not be completed. Please try again.";
        }
        return message;
    }

    private String rootMessage(Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return String.valueOf(cause.getMessage());
    }

    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
