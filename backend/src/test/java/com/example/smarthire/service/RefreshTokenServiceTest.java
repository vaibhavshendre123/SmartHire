package com.example.smarthire.service;

import com.example.smarthire.entity.RefreshToken;
import com.example.smarthire.entity.User;
import com.example.smarthire.exception.SessionExpiredException;
import com.example.smarthire.repository.RefreshTokenRepository;
import com.example.smarthire.repository.UserRepository;
import com.example.smarthire.util.JwtUtil;
import com.example.smarthire.util.RefreshTokenUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The session-rotation contract.
 *
 * <p>These tests are the specification for the security property, not for the
 * plumbing. The property is:</p>
 *
 * <blockquote>a refresh token can be used to mint a session exactly once, and
 * a second use of it tears the session down rather than minting another.</blockquote>
 *
 * <p>Every test that asserts {@link SessionExpiredException} is asserting that
 * an attacker holding a stolen token does not get a working session. Every
 * test that asserts {@code revokeAllForUser} is asserting the deliberate
 * over-reaction when replay is detected: the legitimate client and the
 * attacker are indistinguishable, so neither is allowed to continue.</p>
 *
 * <p>Time is pinned by subclassing the service rather than by waiting: "the
 * token expired" must mean expired at a chosen instant, and a test that
 * slept for the TTL would take the TTL to run.</p>
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    /** Seven days, matching the default in application.properties. */
    private static final long REFRESH_TTL_MS = 604_800_000L;

    /** Six rows are older than this, and are swept by the retention rule. */
    private static final long RETENTION_DAYS = 7L;

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 10, 12, 0, 0);

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenUtil refreshTokenUtil;

    @Mock
    private JwtUtil jwtUtil;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(refreshTokenRepository, userRepository,
                refreshTokenUtil, jwtUtil, REFRESH_TTL_MS, RETENTION_DAYS) {
            @Override
            protected LocalDateTime now() {
                return NOW;
            }
        };
    }

    private static User user(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        return user;
    }

    private static RefreshToken stored(User user, LocalDateTime expiresAt, LocalDateTime revokedAt) {
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setExpiresAt(expiresAt);
        token.setRevokedAt(revokedAt);
        token.setTokenHash("hash-abc");
        return token;
    }

    /* ----------------------------- configuration ------------------------- */

    @Test
    @DisplayName("a non-positive refresh lifetime is rejected at startup, not at first refresh")
    void nonPositiveTtlIsRejected() {
        assertThatThrownBy(() -> new RefreshTokenService(
                refreshTokenRepository, userRepository, refreshTokenUtil, jwtUtil, 0L, RETENTION_DAYS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt.refresh-expiration-ms");
    }

    /* -------------------------------- issue ------------------------------ */

    @Nested
    @DisplayName("issue: minting a fresh pair after a password check")
    class Issue {

        @Test
        @DisplayName("only the hash is persisted - the raw token never reaches the database")
        void storesHashNotRawToken() {
            User user = user(7L, "ada@example.com");
            when(refreshTokenUtil.generate()).thenReturn("RAW-DO-NOT-STORE");
            when(refreshTokenUtil.hash("RAW-DO-NOT-STORE"))
                    .thenReturn("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
            when(jwtUtil.generateToken("ada@example.com")).thenReturn("access-jwt");
            when(jwtUtil.getExpirationMs()).thenReturn(600_000L);

            RefreshTokenService.IssuedTokens issued = service.issue(user);

            ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokenRepository).save(captor.capture());

            assertThat(captor.getValue().getTokenHash())
                    .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
            assertThat(captor.getValue().getTokenHash())
                    .isNotEqualTo(issued.refreshToken())
                    .hasSize(64);
            assertThat(captor.getValue().getUser()).isSameAs(user);
        }

        @Test
        @DisplayName("the refresh deadline is fixed at issue from the pinned clock")
        void deadlineIsSetFromClock() {
            User user = user(7L, "ada@example.com");
            when(refreshTokenUtil.generate()).thenReturn("raw");
            when(refreshTokenUtil.hash("raw")).thenReturn("hash");
            when(jwtUtil.generateToken(anyString())).thenReturn("access-jwt");
            when(jwtUtil.getExpirationMs()).thenReturn(600_000L);

            service.issue(user);

            ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokenRepository).save(captor.capture());

            assertThat(captor.getValue().getExpiresAt())
                    .isEqualTo(NOW.plus(Duration.ofMillis(REFRESH_TTL_MS)));
            assertThat(captor.getValue().getRevokedAt()).isNull();
        }

        @Test
        @DisplayName("the access token carries the configured short lifetime, not the refresh one")
        void accessLifetimeIsTheConfiguredShortOne() {
            User user = user(7L, "ada@example.com");
            when(refreshTokenUtil.generate()).thenReturn("raw");
            when(refreshTokenUtil.hash("raw")).thenReturn("hash");
            when(jwtUtil.generateToken("ada@example.com")).thenReturn("access-jwt");
            when(jwtUtil.getExpirationMs()).thenReturn(600_000L);

            RefreshTokenService.IssuedTokens issued = service.issue(user);

            assertThat(issued.token()).isEqualTo("access-jwt");
            assertThat(issued.expiresInMs()).isEqualTo(600_000L);
            // The refresh window is days; the access window must not inherit it.
            assertThat(issued.expiresInMs()).isLessThan(REFRESH_TTL_MS);
        }
    }

    /* ------------------------------- rotate ------------------------------ */

    @Nested
    @DisplayName("rotate: the only path that continues an existing session")
    class Rotate {

        @Test
        @DisplayName("a live token is consumed and replaced by a new pair")
        void liveTokenRotates() {
            User user = user(7L, "ada@example.com");
            RefreshToken live = stored(user,
                    NOW.plus(Duration.ofMillis(REFRESH_TTL_MS)), null);
            when(refreshTokenUtil.hash("raw")).thenReturn("hash-abc");
            when(refreshTokenRepository.findByTokenHash("hash-abc"))
                    .thenReturn(java.util.Optional.of(live));
            when(refreshTokenRepository.revokeIfLive(eq("hash-abc"), eq(NOW))).thenReturn(1);
            when(refreshTokenUtil.generate()).thenReturn("next-raw");
            when(refreshTokenUtil.hash("next-raw")).thenReturn("next-hash");
            when(jwtUtil.generateToken("ada@example.com")).thenReturn("access-jwt");
            when(jwtUtil.getExpirationMs()).thenReturn(600_000L);

            RefreshTokenService.IssuedTokens issued = service.rotate("raw");

            assertThat(issued.refreshToken()).isEqualTo("next-raw");
            // The old token was revoked rather than deleted, so the row survives
            // as an audit record of a session that existed.
            verify(refreshTokenRepository).revokeIfLive("hash-abc", NOW);

            ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokenRepository).save(captor.capture());
            assertThat(captor.getValue().getTokenHash()).isEqualTo("next-hash");
        }

        @Test
        @DisplayName("an unknown token is rejected without minting anything")
        void unknownTokenIsRejected() {
            when(refreshTokenUtil.hash("made-up")).thenReturn("hash-x");
            when(refreshTokenRepository.findByTokenHash("hash-x"))
                    .thenReturn(java.util.Optional.empty());

            assertThatThrownBy(() -> service.rotate("made-up"))
                    .isInstanceOf(SessionExpiredException.class);

            verify(refreshTokenRepository, never()).save(any());
        }

        @Test
        @DisplayName("a revoked token is reuse, so every session for that user is revoked")
        void revokedTokenIsReuseAndTearsDownTheSession() {
            User user = user(7L, "ada@example.com");
            RefreshToken revoked = stored(user, NOW.plus(Duration.ofDays(1)), NOW.minusMinutes(1));
            when(refreshTokenUtil.hash("raw")).thenReturn("hash-abc");
            when(refreshTokenRepository.findByTokenHash("hash-abc"))
                    .thenReturn(java.util.Optional.of(revoked));

            assertThatThrownBy(() -> service.rotate("raw"))
                    .isInstanceOf(SessionExpiredException.class);

            // The token being already consumed means it is in two places at
            // once. Both holders look identical from here, so the session is
            // torn down rather than letting whoever used it first keep it.
            verify(refreshTokenRepository).revokeAllForUser(7L, NOW);
            verify(refreshTokenRepository, never()).save(any());
        }

        @Test
        @DisplayName("a token that merely aged out does not revoke the user's other sessions")
        void expiredTokenDoesNotTearDownOtherSessions() {
            User user = user(7L, "ada@example.com");
            RefreshToken expired = stored(user, NOW.minusSeconds(1), null);
            when(refreshTokenUtil.hash("raw")).thenReturn("hash-abc");
            when(refreshTokenRepository.findByTokenHash("hash-abc"))
                    .thenReturn(java.util.Optional.of(expired));

            assertThatThrownBy(() -> service.rotate("raw"))
                    .isInstanceOf(SessionExpiredException.class);

            // Expiry on one device is not evidence of theft. Revoking here
            // would sign the user out everywhere because one tab went idle.
            verify(refreshTokenRepository, never()).revokeAllForUser(anyLong(), any());
            verify(refreshTokenRepository, never()).save(any());
        }

        @Test
        @DisplayName("a blank token never reaches the database")
        void blankTokenIsRejectedBeforeLookup() {
            assertThatThrownBy(() -> service.rotate("   "))
                    .isInstanceOf(SessionExpiredException.class);

            verify(refreshTokenRepository, never()).findByTokenHash(anyString());
        }

        @Test
        @DisplayName("losing the consume race is treated as replay: every session is revoked")
        void replayTearsDownTheWholeSession() {
            User user = user(7L, "ada@example.com");
            RefreshToken live = stored(user, NOW.plus(Duration.ofDays(1)), null);
            when(refreshTokenUtil.hash("raw")).thenReturn("hash-abc");
            when(refreshTokenRepository.findByTokenHash("hash-abc"))
                    .thenReturn(java.util.Optional.of(live));
            // Someone else consumed it between the read and this write: a
            // replay of a token that was already used.
            when(refreshTokenRepository.revokeIfLive(eq("hash-abc"), eq(NOW))).thenReturn(0);

            assertThatThrownBy(() -> service.rotate("raw"))
                    .isInstanceOf(SessionExpiredException.class);

            // The legitimate client and the attacker are indistinguishable, so
            // neither keeps a session: revoke the lot rather than guessing.
            verify(refreshTokenRepository).revokeAllForUser(7L, NOW);
            verify(refreshTokenRepository, never()).save(any());
        }
    }

    /* ------------------------------ revocation --------------------------- */

    @Nested
    @DisplayName("revocation: what logout and password change do")
    class Revocation {

        @Test
        @DisplayName("logout revokes every live session for the user")
        void logoutRevokesEverything() {
            User user = user(7L, "ada@example.com");
            when(refreshTokenRepository.revokeAllForUser(7L, NOW)).thenReturn(3);

            assertThat(service.revokeAllFor(user)).isEqualTo(3);
        }

        @Test
        @DisplayName("the sweep deletes only rows that aged out past the retention window")
        void sweepUsesRetentionCutoff() {
            when(refreshTokenRepository.deleteExpiredBefore(NOW.minus(Duration.ofDays(RETENTION_DAYS))))
                    .thenReturn(2);

            assertThat(service.purgeExpired()).isEqualTo(2);
        }
    }

    /* ------------------------------- predicate --------------------------- */

    @Nested
    @DisplayName("isUsableAt: the single predicate every caller branches on")
    class UsablePredicate {

        private final LocalDateTime expiry = NOW.plus(Duration.ofDays(1));

        @Test
        @DisplayName("live and unexpired is usable")
        void liveAndUnexpired() {
            assertThat(stored(user(1L, "a@b.c"), expiry, null).isUsableAt(NOW)).isTrue();
        }

        @Test
        @DisplayName("revoked is unusable even before it expires")
        void revokedBeatsUnexpired() {
            assertThat(stored(user(1L, "a@b.c"), expiry, NOW.minusHours(1)).isUsableAt(NOW)).isFalse();
        }

        @Test
        @DisplayName("expired is unusable even if never revoked")
        void expiredBeatsUnrevoked() {
            assertThat(stored(user(1L, "a@b.c"), NOW.minusSeconds(1), null).isUsableAt(NOW)).isFalse();
        }

        @Test
        @DisplayName("exactly at the deadline is unusable - the window is open, not half-open")
        void exactlyAtDeadlineIsUnusable() {
            assertThat(stored(user(1L, "a@b.c"), NOW, null).isUsableAt(NOW)).isFalse();
        }
    }
}
