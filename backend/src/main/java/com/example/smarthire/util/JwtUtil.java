package com.example.smarthire.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.function.Function;

/**
 * Issues and validates the API's bearer tokens.
 *
 * <h2>Hardening applied here</h2>
 * <ul>
 *   <li><b>Key derived once, at startup.</b> {@code jwt.secret} is rejected
 *       during boot if it is missing or shorter than 32 bytes — HS256 with a
 *       short key is brute-forceable, and failing at startup is far better
 *       than minting weak tokens for a week.</li>
 *   <li><b>Lifetime comes from configuration</b> ({@code jwt.access-expiration-ms})
 *       instead of a hardcoded 10 hours, so environments can shorten it
 *       without a rebuild.</li>
 *   <li><b>Non-deprecated jjwt 0.11 API</b>: {@code parserBuilder()} +
 *       {@code SecretKey} rather than the 0.9-era string-key overloads.</li>
 * </ul>
 *
 * <p>Only the signed payload is trusted; the role is deliberately not a
 * claim. Roles are read from the database on every request, so disabling an
 * account takes effect on the next call rather than at token expiry.</p>
 */
@Component
public class JwtUtil {

    /** 256-bit minimum for HMAC-SHA256. */
    static final int MIN_SECRET_BYTES = 32;

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-expiration-ms}")
    private long expirationMs;

    private SecretKey key;

    @PostConstruct
    void initKey() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret must be at least " + MIN_SECRET_BYTES
                            + " bytes. Generate one with: openssl rand -hex 64");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        return claimsResolver.apply(extractAllClaims(token));
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    /**
     * Issues a token with the configured access lifetime
     * ({@code jwt.access-expiration-ms}).
     */
    public String generateToken(String email) {
        return generateToken(email, expirationMs);
    }

    /**
     * Issues a token with an explicit lifetime.
     *
     * <p>Refresh rotation needs this: the access token is deliberately
     * short-lived (minutes), while the refresh token is long-lived (days). The
     * configured lifetime stays the default so nothing else changes, and this
     * overload lets the auth service mint the short one without a second
     * configuration key that could drift from the first.</p>
     *
     * <p>A non-positive lifetime is rejected rather than clamped. Minting a
     * token that is already expired would surface as an unexplained 401 later;
     * minting one with a negative lifetime is never what the caller meant.</p>
     *
     * @param lifetimeMs how long the token is valid, in milliseconds
     */
    public String generateToken(String email, long lifetimeMs) {
        if (lifetimeMs <= 0) {
            throw new IllegalArgumentException(
                    "lifetimeMs must be positive, got " + lifetimeMs);
        }
        Date now = new Date();
        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + lifetimeMs))
                .signWith(key)
                .compact();
    }

    /**
     * The configured access-token lifetime, in milliseconds.
     *
     * <p>Exposing it lets the auth service log how long a token it just minted
     * lives, and lets tests assert the short-lived/long-lived split is
     * actually configured rather than merely intended.</p>
     */
    public long getExpirationMs() {
        return expirationMs;
    }

    public boolean validateToken(String token, UserDetails userDetails) {
        final String email = extractEmail(token);
        return email.equals(userDetails.getUsername()) && !isTokenExpired(token);
    }
}
