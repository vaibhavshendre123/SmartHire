package com.example.smarthire.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a refresh token cannot be used to continue a session: it was
 * revoked, it has already been rotated, or it has aged out.
 *
 * <p>Maps to HTTP 401, the correct status for "this request is not
 * authenticated", but carries {@link ApiErrorCode#SESSION_EXPIRED} rather than
 * {@link ApiErrorCode#UNAUTHORIZED} so a client can tell the two apart:</p>
 *
 * <ul>
 *   <li>{@code UNAUTHORIZED} — the credentials were wrong. Retrying may
 *       work.</li>
 *   <li>{@code SESSION_EXPIRED} — the session is over. Retrying will not
 *       work, and retrying a refresh specifically is actively harmful, because
 *       rotation makes each refresh token single-use: presenting it again is
 *       indistinguishable from a replay of a stolen token.</li>
 * </ul>
 *
 * <p>Deliberately carries no detail about <i>which</i> of the three happened.
 * A caller cannot fix any of them differently, and the distinction would tell
 * an attacker holding a stolen token whether it was revoked or merely
 * expired.</p>
 */
public class SessionExpiredException extends ApiException {

    public SessionExpiredException() {
        this("Your session has ended. Please sign in again.");
    }

    public SessionExpiredException(String message) {
        super(message, ApiErrorCode.SESSION_EXPIRED);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.UNAUTHORIZED;
    }
}
