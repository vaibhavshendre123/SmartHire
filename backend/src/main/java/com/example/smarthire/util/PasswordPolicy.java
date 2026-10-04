package com.example.smarthire.util;

import java.util.Locale;
import java.util.Set;

/**
 * Password policy for self-service registration.
 *
 * <p>Length alone is a poor proxy for strength: {@code password123} is 11
 * characters and appears in every credential-stuffing list. This checks the
 * length, a curated list of the passwords attackers try first, and trivially
 * degenerate strings — all without shipping a 100 MB breach corpus to the
 * server on every request.</p>
 *
 * <p>The trailing-digit strip matters because appending digits is the most
 * common way a "strong looking" password stays weak: {@code password1} and
 * {@code password2024} both reduce to {@code password}. It strips digits only,
 * so an already-random value like {@code Secret123!} is left alone rather than
 * being penalised for ending in punctuation.</p>
 */
public final class PasswordPolicy {

    /** Minimum length. Existing accounts may be shorter; new ones may not. */
    public static final int MIN_LENGTH = 10;

    /** Upper bound set by BCrypt, which truncates past 72 bytes. */
    public static final int MAX_LENGTH = 72;

    /**
     * The passwords that dominate breach corpora and credential-stuffing
     * lists, lowercased and without trailing digits.
     */
    private static final Set<String> COMMON = Set.of(
            "password", "passw0rd", "pass", "letmein", "welcome", "admin",
            "administrator", "root", "guest", "user", "test", "test1234",
            "iloveyou", "princess", "sunshine", "monkey", "dragon", "football",
            "baseball", "superman", "batman", "trustno1", "starwars",
            "whatever", "qazwsx", "qwerty", "qwertyuiop", "asdfghjkl",
            "zxcvbnm", "1q2w3e4r", "1qaz2wsx", "abc123", "abcd1234",
            "abcdefghijkl", "passwordpassword", "secret", "changeme",
            "default", "database", "mysql", "oracle", "postgres", "smarthire",
            "recruiter", "candidate", "company", "hiring", "job", "jobs",
            "freedom", "nothing", "computer", "internet", "shadow", "michael",
            "jennifer", "hunter", "ranger", "soccer", "killer", "harley",
            "buster", "thomas", "tigger", "robert", "access", "flower",
            "summer", "winter", "spring", "autumn", "january", "december",
            "qwerty123", "password1", "password12", "password123",
            "welcome123", "admin123", "root123", "letmein123",
            "changeme123", "secret123");

    private PasswordPolicy() {
    }

    /**
     * @return {@code null} when the password is acceptable, otherwise a
     *         message safe to show the caller
     */
    public static String rejectIfWeak(String password) {
        if (password == null || password.isBlank()) {
            return "password is required";
        }
        if (password.length() < MIN_LENGTH) {
            return "password must be at least " + MIN_LENGTH + " characters";
        }
        if (password.length() > MAX_LENGTH) {
            return "password must be at most " + MAX_LENGTH + " characters";
        }

        String folded = password.toLowerCase(Locale.ROOT);
        if (isDegenerate(folded)) {
            return "password must not be a single repeated character";
        }
        if (COMMON.contains(folded) || COMMON.contains(stripTrailingDigits(folded))) {
            return "password is too common. Choose something harder to guess.";
        }
        return null;
    }

    /** {@code password2024} -> {@code password}; {@code secret123!} unchanged. */
    private static String stripTrailingDigits(String value) {
        int end = value.length();
        while (end > 0 && Character.isDigit(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    /** Rejects {@code aaaaaaaaaa} and friends, which pass every length rule. */
    private static boolean isDegenerate(String value) {
        char first = value.charAt(0);
        for (int i = 1; i < value.length(); i++) {
            if (value.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }
}
