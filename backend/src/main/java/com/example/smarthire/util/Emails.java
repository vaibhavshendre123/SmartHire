package com.example.smarthire.util;

import java.util.Locale;

/**
 * Single source of truth for how an email address is stored and looked up.
 *
 * <p>Previously registration did {@code trim()} only, and only on the value
 * written to the database — the existence check ran against the raw input
 * first. Two consequences:</p>
 * <ol>
 *   <li>{@code Ada@Example.com} and {@code ada@example.com} could both be
 *       registered as separate accounts if the column collation allowed
 *       it.</li>
 *   <li>A user could register as one casing and then be unable to log in with
 *       another, because the lookup key differed from the stored key.</li>
 * </ol>
 *
 * <p>Normalising in one place means the check, the write, and every subsequent
 * lookup can never disagree.</p>
 */
public final class Emails {

    private Emails() {
    }

    /**
     * Trims surrounding whitespace and lowercases using {@code Locale.ROOT}
     * (never the default locale — {@code "I"} lowercases to {@code "ı"} under
     * Turkish rules, which would silently corrupt the address).
     */
    public static String normalize(String email) {
        if (email == null) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
