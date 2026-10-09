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
 *   <li><b>Lifetime comes from configuration</b> ({@code jwt.expiration-ms})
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

    @Value("${jwt.expiration-ms}")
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
     * @throws JwtException for a malformed token, a bad signature or an
     *                       expired one — callers treat every case the same:
     *                       the caller is simply not authenticated
     */
    public String generateToken(String email) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
    }

    public boolean validateToken(String token, UserDetails userDetails) {
        final String email = extractEmail(token);
        return email.equals(userDetails.getUsername()) && !isTokenExpired(token);
    }
}
