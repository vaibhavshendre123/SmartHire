package com.example.smarthire.service;

import com.example.smarthire.entity.RefreshToken;
import com.example.smarthire.entity.User;
import com.example.smarthire.exception.SessionExpiredException;
import com.example.smarthire.repository.RefreshTokenRepository;
import com.example.smarthire.repository.UserRepository;
import com.example.smarthire.util.JwtUtil;
import com.example.smarthire.util.RefreshTokenUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Issues and rotates the two token halves of a session.
 *
 * <h2>The problem this solves</h2>
 *
 * <p>Before this existed, a session was a single JWT with a ten hour
 * lifetime. Because a JWT is verified by signature alone, no instance can
 * revoke one before it expires. So a token lifted out of localStorage
 * remained a working credential for up to ten hours, and changing a password
 * did nothing to tokens already in the wild.</p>
 *
 * <h2>How rotation closes it</h2>
 *
 * <p>The session is now two halves with different properties:</p>
 * <ul>
 *   <li><b>Access token</b> — the same JWT, but minutes rather than hours.
 *       Still stateless, still not revocable; that is fine, because its
 *       short life bounds the damage to minutes.</li>
 *   <li><b>Refresh token</b> — long-lived, and stored server-side as a hash,
 *       so it <i>can</i> be revoked.</li>
 * </ul>
 *
 * <p>Each refresh consumes the presented token and issues a new pair. A
 * stolen refresh token is therefore usable at most once, and only until the
 * legitimate client refreshes first — at which point the stolen copy is
 * rejected and, because presenting a token that was already consumed is not
 * something a legitimate client ever does, the whole session is treated as
 * compromised and torn down.</p>
 *
 * <h2>Why the replay path revokes the session</h2>
 *
 * <p>Seeing an already-consumed token means exactly one of two things: the
 * attacker and the legitimate client raced, or the token was stolen and both
 * are using it. There is no way to tell them apart, and no safe way to
 * continue — so the service revokes every live session for that user and
 * forces a fresh sign-in. This is deliberately aggressive: the alternative is
 * leaving a live attacker in a session nobody knows about.</p>
 *
 * <h2>What is NOT protected here</h2>
 *
 * <p>This does not defend against JavaScript running in the page. A token in
 * {@code localStorage} is readable by any script the origin loads, including
 * an injected one, and a refresh token there is no safer than the access
 * token was. Closing that needs an {@code httpOnly} cookie, which changes
 * the CSRF posture and the frontend's storage model; it is recorded in the
 * API contract as deliberately not done rather than half-done here.</p>
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final RefreshTokenUtil refreshTokenUtil;
    private final JwtUtil jwtUtil;

    /** How long a refresh token stays renewable. */
    private final Duration refreshTtl;

    /** How long an expired row lingers for audit before the sweep deletes it. */
    private final Duration retention;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
                               UserRepository userRepository,
                               RefreshTokenUtil refreshTokenUtil,
                               JwtUtil jwtUtil,
                               @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs,
                               @Value("${refresh-tokens.retention-days:7}") long retentionDays) {
        if (refreshExpirationMs <= 0) {
            throw new IllegalStateException(
                    "jwt.refresh-expiration-ms must be positive, got " + refreshExpirationMs);
        }
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.refreshTokenUtil = refreshTokenUtil;
        this.jwtUtil = jwtUtil;
        this.refreshTtl = Duration.of(refreshExpirationMs, ChronoUnit.MILLIS);
        this.retention = Duration.ofDays(retentionDays);
    }

    /**
     * Mints a fresh access + refresh pair for a user who has just proved who
     * they are.
     *
     * <p>Called after a successful password check, never before it. The
     * access token is deliberately short-lived; see the class Javadoc.</p>
     *
     * @return the pair, with {@code refreshToken} as the only chance to read
     *         the raw token — it is never retrievable again
     */
    @Transactional
    public IssuedTokens issue(User user) {
        String rawRefresh = refreshTokenUtil.generate();

        RefreshToken stored = new RefreshToken();
        stored.setTokenHash(refreshTokenUtil.hash(rawRefresh));
        stored.setUser(user);
        stored.setExpiresAt(now().plus(refreshTtl));
        refreshTokenRepository.save(stored);

        String access = jwtUtil.generateToken(user.getEmail());
        return new IssuedTokens(access, rawRefresh, jwtUtil.getExpirationMs());
    }

    /**
     * Exchanges a refresh token for a new pair, consuming the old one.
     *
     * <p><b>{@code noRollbackFor} is load-bearing, not incidental.</b>
     * {@link SessionExpiredException} is a {@code RuntimeException}, so the
     * default rollback rule undoes everything this method wrote — including
     * the {@code revokeAllForUser} call made immediately before throwing it.
     * Without this attribute the reuse-revocation would execute and then be
     * silently rolled back, leaving the stolen session live while reporting
     * 401 to the caller: the security control would appear to work in every
     * unit test (a mock has no transaction) and do nothing in production.</p>
     *
     * @throws SessionExpiredException when the token is unknown, revoked,
     *         already used, or aged out. All four mean the same thing to the
     *         caller: sign in again.
     */
    @Transactional(noRollbackFor = SessionExpiredException.class)
    public IssuedTokens rotate(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new SessionExpiredException();
        }
        String hash = refreshTokenUtil.hash(rawRefreshToken);

        Optional<RefreshToken> existing = refreshTokenRepository.findByTokenHash(hash);
        if (existing.isEmpty()) {
            // Unknown token. Either it was swept, or it was never issued, or
            // the client is replaying something it found elsewhere. The first
            // two are indistinguishable from the third, so treat it the same.
            log.warn("Refresh rejected: no such token");
            throw new SessionExpiredException();
        }

        RefreshToken current = existing.get();
        LocalDateTime now = now();

        if (!current.isUsableAt(now)) {
            // Two different failures share this branch, and they must NOT be
            // treated the same way.
            //
            // revokedAt != null means this token was already consumed - by a
            // legitimate rotation, or by whoever stole it. That is reuse, and
            // reuse is the signal that a token is in two places at once. The
            // two holders cannot be told apart, so the session is torn down
            // rather than letting whoever got there first keep it: an attacker
            // who spends a stolen token first would otherwise hold a live
            // session while the victim is silently logged out and never
            // learns anything was wrong.
            //
            // expired is benign. A session that aged out on one device says
            // nothing about theft, and revoking every session here would log
            // the user out of all their devices simply because one tab let a
            // token sit too long.
            if (current.getRevokedAt() != null) {
                log.warn("Refresh token reuse detected for user {}; revoking every session",
                        current.getUser().getId());
                refreshTokenRepository.revokeAllForUser(current.getUser().getId(), now);
            }
            throw new SessionExpiredException();
        }

        // Read the row's values BEFORE the bulk update below. revokeIfLive runs
        // with clearAutomatically=true, which clears the persistence context and
        // detaches this row together with its lazy user proxy; reading through
        // that proxy afterwards throws LazyInitializationException, because a
        // detached proxy has no session to initialise itself from.
        //
        // The email must be read here specifically: getId() on a proxy does not
        // initialise it (the identifier is cached in the proxy), but getEmail()
        // does, and that is what fails once the context is gone.
        User user = current.getUser();
        String email = user.getEmail();

        // Consume the token BEFORE issuing its successor. If this update
        // touches no row, someone else consumed it in the gap between the
        // read above and this write - a replay - so the session is torn down
        // rather than issuing a second live pair from one token.
        int consumed = refreshTokenRepository.revokeIfLive(hash, now);
        if (consumed == 0) {
            log.warn("Refresh replay detected for user {}; revoking every session",
                    user.getId());
            refreshTokenRepository.revokeAllForUser(user.getId(), now);
            throw new SessionExpiredException();
        }

        String rawRefresh = refreshTokenUtil.generate();

        RefreshToken next = new RefreshToken();
        next.setTokenHash(refreshTokenUtil.hash(rawRefresh));
        // The user reference is detached by the clear above. That is safe here
        // and only here: this association declares no cascade, so Hibernate
        // writes user_id from the identifier and never tries to persist the
        // detached entity itself.
        next.setUser(user);
        next.setExpiresAt(now.plus(refreshTtl));
        refreshTokenRepository.save(next);

        String access = jwtUtil.generateToken(email);
        return new IssuedTokens(access, rawRefresh, jwtUtil.getExpirationMs());
    }

    /**
     * Ends every live session belonging to a user.
     *
     * <p>Wired to logout and to password change. Password change is the one
     * that matters most: a user changing their password has usually just
     * discovered something is wrong, and until now that discovery did nothing
     * to tokens already issued.</p>
     *
     * @return how many sessions ended, for logging and for telling the user
     *         how many other devices were signed out
     */
    @Transactional
    public int revokeAllFor(User user) {
        return refreshTokenRepository.revokeAllForUser(user.getId(), now());
    }

    /**
     * Deletes rows that aged out more than {@code retention} ago.
     *
     * <p>An expired token cannot be used, so beyond the retention window it
     * holds no audit value and only costs space. Safe to call at any time;
     * the application does it at startup, which is enough at this scale.</p>
     *
     * @return how many rows were deleted
     */
    @Transactional
    public int purgeExpired() {
        return refreshTokenRepository.deleteExpiredBefore(now().minus(retention));
    }

    /**
     * The current time.
     *
     * <p>Not inlined into the methods above because expiry and revocation are
     * precisely the logic that is painful to test against a moving clock:
     * "the token expired" needs a token that is expired <i>now</i>, which
     * means waiting, or pretending. Tests pin this instead of waiting — see
     * RefreshTokenServiceTest for the approach.</p>
     */
    protected LocalDateTime now() {
        return LocalDateTime.now();
    }

    /**
     * The two halves of a session.
     *
     * @param token          the access token (JWT, minutes)
     * @param refreshToken   the refresh token — raw, shown once, then only its
     *                       hash exists on the server
     * @param expiresInMs    the access token's lifetime, so a client can
     *                       refresh before expiry rather than waiting for a
     *                       401
     */
    public record IssuedTokens(String token, String refreshToken, long expiresInMs) {
    }
}
