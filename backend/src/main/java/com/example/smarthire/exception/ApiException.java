package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;

/**
 * Base type for every deliberate, client-visible failure raised by the
 * service layer.
 *
 * <p>Carrying the {@link ApiErrorCode} on the exception (rather than having
 * each handler guess it from the message) is what lets a caller branch on
 * {@code ALREADY_APPLIED} without parsing English, while the HTTP status stays
 * the single source of truth for "how serious was this".</p>
 */
public abstract class ApiException extends RuntimeException {

    private final ApiErrorCode code;

    protected ApiException(String message, ApiErrorCode code) {
        super(message);
        this.code = code;
    }

    public ApiErrorCode getCode() {
        return code;
    }

    public abstract HttpStatus getStatus();
}
