package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when an authenticated caller tries to touch a resource that belongs
 * to somebody else. Mapped to HTTP 403 by the GlobalExceptionHandler.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }

    public HttpStatus getStatus() {
        return HttpStatus.FORBIDDEN;
    }
}
