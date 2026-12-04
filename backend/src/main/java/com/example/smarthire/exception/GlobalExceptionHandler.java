package com.example.smarthire.exception;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * Converts every exception into an RFC 7807 {@link ProblemDetail} body with a
 * consistent {@code message} extension.
 *
 * <p>Three hardening rules are enforced here:</p>
 * <ol>
 *   <li><b>No internal details escape.</b> Hibernate/SQL messages (constraint
 *       names, statement text) are replaced with a generic message and only
 *       logged server-side.</li>
 *   <li><b>Correct status codes.</b> Previously {@code AccessDeniedException}
 *       thrown by Spring Security fell through to the {@code RuntimeException}
 *       catch-all and was reported as a <b>500</b>; authorization failures are
 *       403 and authentication failures 401.</li>
 *   <li><b>Generic auth messages.</b> Login failures never disclose whether an
 *       account exists — every credential failure reads "Invalid email or
 *       password".</li>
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
    public ResponseEntity<ProblemDetail> handleNotFound(NotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(), ex.getCode());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ProblemDetail> handleForbidden(ForbiddenException ex) {
        return ProblemDetails.of(HttpStatus.FORBIDDEN, ex.getMessage(), ex.getCode());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ProblemDetail> handleConflict(ConflictException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(), ex.getCode());
    }

    /** A well-formed request that the record's current state forbids. */
    @ExceptionHandler(InvalidTransitionException.class)
    public ResponseEntity<ProblemDetail> handleInvalidTransition(InvalidTransitionException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(), ex.getCode());
    }

    /**
     * A refresh token that cannot continue a session (revoked, rotated, or
     * aged out).
     *
     * <p>Status comes from the exception, which reports 401, but the code is
     * {@code SESSION_EXPIRED} rather than {@code UNAUTHORIZED} so the client
     * knows to sign in from scratch instead of retrying — a retry would
     * present the same single-use token again and look like a replay.</p>
     */
    @ExceptionHandler(SessionExpiredException.class)
    public ResponseEntity<ProblemDetail> handleSessionExpired(SessionExpiredException ex) {
        return ProblemDetails.of(ex.getStatus(), ex.getMessage(), ex.getCode());
    }

    /* ------------------------------ Spring Security ------------------------ */

    /**
     * Thrown by access checks in the service/controller layer.
     *
     * <p>Without this handler the exception (which roots at
     * {@link RuntimeException}) was swallowed by the catch-all and returned as
     * a 500 — turning every authorization denial into a server fault.</p>
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Access denied: {}", ex.getMessage());
        return ProblemDetails.of(HttpStatus.FORBIDDEN, "You do not have permission to perform this action");
    }

    /** Bad credentials. Never echoes which half of the pair was wrong. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        log.info("Authentication failed: {}", ex.getClass().getSimpleName());
        return ProblemDetails.of(HttpStatus.UNAUTHORIZED, "Invalid email or password",
                ApiErrorCode.INVALID_CREDENTIALS);
    }

    /* ------------------------------ Bean validation ------------------------ */

    /**
     * Turn {@code @Valid} failures into a single readable message listing the
     * offending fields, e.g. "title: Job title is required, location: Location
     * is required".
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining(", "));

        if (message.isBlank()) {
            message = "Please check the information you entered and try again.";
        }
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, message, ApiErrorCode.VALIDATION_ERROR);
    }

    /** A single violated {@code @ConstraintViolation} (e.g. on a path variable). */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .distinct()
                .collect(Collectors.joining(", "));
        return ProblemDetails.of(HttpStatus.BAD_REQUEST,
                message.isBlank() ? "The request contains invalid values" : message);
    }

    /* ------------------------------ Database ------------------------------- */

    /**
     * A unique-key violation means the caller tried to create something that
     * already exists — that is a 409, and the raw constraint text must not
     * reach the client.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Database constraint violated: {}", rootMessage(ex));
        return ProblemDetails.of(HttpStatus.CONFLICT,
                "The record already exists or conflicts with existing data");
    }

    /* ---------------------- Request parsing / binding ---------------------- */

    /**
     * A bad path/query parameter type (e.g. {@code status=BOGUS} for an enum,
     * or {@code id=abc} for a Long). Without an explicit handler this would
     * fall through to the catch-all and be reported as a 500.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST,
                "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'");
    }

    /** Body was not valid JSON, or did not bind to the expected DTO. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadable(HttpMessageNotReadableException ex) {
        log.warn("Unreadable request body: {}", ex.getMessage());
        return ProblemDetails.of(HttpStatus.BAD_REQUEST,
                "The request body is missing or malformed");
    }

    /** A required @RequestParam was not supplied. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ProblemDetail> handleMissingParam(MissingServletRequestParameterException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST,
                "Missing required parameter '" + ex.getParameterName() + "'");
    }

    /** Wrong HTTP verb for an existing path (e.g. DELETE /jobs). */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex) {
        return ProblemDetails.of(HttpStatus.METHOD_NOT_ALLOWED,
                "Method '" + ex.getMethod() + "' is not supported for this endpoint");
    }

    /** Wrong content type (e.g. text/plain where JSON is required). */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex) {
        return ProblemDetails.of(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Content type '" + ex.getContentType() + "' is not supported. Use application/json");
    }

    /** Unknown path — previously surfaced through the generic Boot error page. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoResource(NoResourceFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, "The requested resource does not exist");
    }

    /* ------------------------------ Catch-all ------------------------------ */

    /**
     * A file larger than {@code spring.servlet.multipart.max-file-size}.
     *
     * <p>Without this it lands in the RuntimeException catch-all as a 500 —
     * a client sending a 6 MB PDF is a client error with a perfectly good
     * message available, and reporting it as a server fault is both wrong and
     * useless to whoever hit it.</p>
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return ProblemDetails.of(HttpStatus.PAYLOAD_TOO_LARGE,
                "That file is too large. Upload a resume under 5 MB.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, safeMessage(ex));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ProblemDetail> handleRuntime(RuntimeException ex) {
        // Anything unrecognised is a server fault, not a client error.
        log.error("Unhandled runtime exception", ex);
        return ProblemDetails.of(HttpStatus.INTERNAL_SERVER_ERROR,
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
}
