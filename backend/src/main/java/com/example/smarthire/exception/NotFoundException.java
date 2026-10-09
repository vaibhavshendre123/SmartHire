package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;

/**
 * "There is nothing here for you" — mapped to HTTP 404.
 *
 * <p>Deliberately used instead of 403 for resources the caller may not see:
 * a 403 would confirm that an unpublished job or someone else's draft
 * exists.</p>
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        this(message, ApiErrorCode.NOT_FOUND);
    }

    public NotFoundException(String message, ApiErrorCode code) {
        super(message, code);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.NOT_FOUND;
    }
}
