package com.example.smarthire.util;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Generates refresh tokens and the hashes they are stored under.
 *
 * <h2>Why hash at all</h2>
 *
 * <p>The token is a bearer credential: whoever holds it can mint access
 * tokens. Persisting it directly would mean a database dump — or a backup
 * sent to a third party, or a row logged by a proxy — hands over working
 * sessions. Storing only the SHA-256 hash means the dump yields nothing
 * usable, because reversing the hash would require breaking SHA-256. Lookup
 * is by hash, which stays a single indexed equality match, so hashing costs
 * nothing at read time.</p>
 *
 * <p>A slow password hash such as bcrypt is deliberately not used here. That
 * trade is the opposite of the one for passwords: a password is low-entropy
 * and worth slowing an attacker down, while a refresh token is already
 * 256 bits of randomness, so there is nothing to brute-force and the extra
 * cost would be paid on every refresh.</p>
 *
 * <h2>Why 32 random bytes</h2>
 *
 * <p>{@code SecureRandom}, 32 bytes, Base64url without padding — about 43
 * characters. That gives 256 bits, so guessing one is not a practical attack.
 * URL-safe encoding keeps the token valid in a header or a JSON body without
 * escaping.</p>
 */
@Component
public class RefreshTokenUtil {

    /** 32 bytes = 256 bits. The security of the whole scheme rests on this. */
    static final int TOKEN_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Mints a new refresh token.
     *
     * <p>Unpredictability is the entire security property here, so the bytes
     * come from {@link SecureRandom} and never from {@code Random} or a
     * timestamp. Two calls never collide in practice at 256 bits, and the
     * unique constraint on the stored hash is the backstop if one somehow
     * did.</p>
     *
     * @return the raw token, returned to the client exactly once
     */
    public String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * The value that is actually persisted, in place of the raw token.
     *
     * <p>SHA-256, hex-encoded to the 64 characters the column allows.
     * Hex rather than Base64 because it is unambiguous in a log or a manual
     * query, and the column is sized for it.</p>
     *
     * @param token the raw token, never persisted
     * @return its 64-character hex digest
     * @throws IllegalArgumentException if the digest algorithm is missing —
     *         SHA-256 is in every JVM, so this can only mean a broken
     *         runtime, and failing loudly beats silently storing a token
     *         in the clear
     */
    public String hash(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("refresh token must not be blank");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return toHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable on this JVM", ex);
        }
    }

    /** Hex-encodes bytes, zero-padding each so the length never shrinks. */
    private static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            hex.append(Character.forDigit((b >> 4) & 0xF, 16));
            hex.append(Character.forDigit(b & 0xF, 16));
        }
        return hex.toString();
    }
}
