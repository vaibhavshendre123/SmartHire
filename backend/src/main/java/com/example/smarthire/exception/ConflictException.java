package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown for genuine conflicts (duplicate email, duplicate profile,
 * duplicate application). Mapped to HTTP 409, which is the correct status
 * for "the state of the resource makes this request impossible" — the old
 * code reported these as 400.
 */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        this(message, ApiErrorCode.CONFLICT);
    }

    public ConflictException(String message, ApiErrorCode code) {
        super(message, code);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.CONFLICT;
    }
}
