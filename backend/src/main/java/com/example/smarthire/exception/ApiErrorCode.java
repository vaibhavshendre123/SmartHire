package com.example.smarthire.exception;

/**
 * Stable, machine-readable error codes returned in the {@code code} extension
 * of every error response.
 *
 * <p>Clients branch on {@code code} rather than on English sentences, so a
 * message can be reworded (or localised) without breaking them. The set is
 * deliberately small: a code exists only where a caller genuinely needs to
 * tell two failures apart.</p>
 *
 * <p>Codes are additive — new ones may appear at any time, so clients must
 * treat an unknown code as "generic failure of the given HTTP status".</p>
 */
public enum ApiErrorCode {

    /* ---- generic (derived from the HTTP status when no specific code) ---- */
    VALIDATION_ERROR,
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    METHOD_NOT_ALLOWED,
    UNSUPPORTED_MEDIA_TYPE,
    RATE_LIMITED,
    INTERNAL_ERROR,

    /* ---- business-specific --------------------------------------------- */
    /** The email already has an account. */
    EMAIL_ALREADY_EXISTS,
    /** Credentials rejected. Never says which half was wrong. */
    INVALID_CREDENTIALS,
    /** Job does not exist, or is not visible to this caller. */
    JOB_NOT_FOUND,
    /** Job exists but is paused/closed and takes no more applications. */
    JOB_CLOSED,
    /** Candidate already applied to this job. */
    ALREADY_APPLIED,
    /** Candidate has no profile yet. */
    PROFILE_NOT_FOUND,
    /** An illegal state transition was requested (job or application). */
    INVALID_TRANSITION,
    /** The record is owned by somebody else. */
    NOT_OWNER
}
