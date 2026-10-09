package com.example.smarthire.exception;

/**
 * An illegal lifecycle move (job {@code CLOSED -> PUBLISHED} when the rules
 * forbid it, application {@code APPLIED -> OFFERED}).
 *
 * <p>A conflict rather than a validation error: the request was well formed,
 * but the current state of the record makes it impossible.</p>
 */
public class InvalidTransitionException extends ConflictException {

    public InvalidTransitionException(String message) {
        super(message, ApiErrorCode.INVALID_TRANSITION);
    }
}
