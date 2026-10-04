package com.example.smarthire.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyAndEmailTest {

    /* --------------------------- password policy -------------------------- */

    @Test
    @DisplayName("the project's existing development password still passes")
    void existingDevPasswordAccepted() {
        // Used by smoke-test.ps1, integration-test.ps1 and the seeded dev
        // accounts. It is not in any breach list under this exact spelling,
        // so raising the policy does not invalidate the fixtures.
        assertThat(PasswordPolicy.rejectIfWeak("Secret123!")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Correct-Horse-Battery-9",
            "a-perfectly-reasonable-passphrase",
            "Tr0ubadour&Thistle",
            "kY7#mQ2$vL9!pR4@"
    })
    @DisplayName("strong passwords are accepted")
    void strongPasswordsAccepted(String password) {
        assertThat(PasswordPolicy.rejectIfWeak(password)).isNull();
    }

    @Test
    @DisplayName("passwords under 10 characters are rejected")
    void shortPasswordsRejected() {
        assertThat(PasswordPolicy.rejectIfWeak("123456789"))
                .contains(String.valueOf(PasswordPolicy.MIN_LENGTH));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "password123",   // in every breach corpus
            "PASSWORD123",   // case does not defeat the check
            "welcome123",
            "letmein",
            "iloveyou",
            "changeme",
            "qwertyuiop",    // long enough, still trivially guessable
            "aaaaaaaaaa",    // passes every length rule
            "password"
    })
    @DisplayName("common and degenerate passwords are rejected")
    void commonPasswordsRejected(String password) {
        assertThat(PasswordPolicy.rejectIfWeak(password)).isNotNull();
    }

    @Test
    @DisplayName("trailing digits are stripped before the common-password lookup")
    void trailingDigitsStripped() {
        // 11 characters, so it clears the length rule — it is caught because
        // "secret123" -> "secret" is on the list.
        assertThat(PasswordPolicy.rejectIfWeak("secret123")).isNotNull();
    }

    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("a missing password is reported, not accepted")
    void blankPasswordsRejected(String password) {
        assertThat(PasswordPolicy.rejectIfWeak(password)).isNotNull();
    }

    /* ------------------------------ normalisation -------------------------- */

    @Test
    @DisplayName("emails are trimmed and lowercased")
    void emailNormalised() {
        assertThat(Emails.normalize("  Ada@Example.COM  ")).isEqualTo("ada@example.com");
        assertThat(Emails.normalize("ada@example.com")).isEqualTo("ada@example.com");
    }

    @Test
    @DisplayName("a null email stays null rather than throwing")
    void nullEmailStaysNull() {
        assertThat(Emails.normalize(null)).isNull();
    }

    @Test
    @DisplayName("normalisation is locale-independent (Turkish dotted/dotless I)")
    void localeIndependent() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            // Under Turkish rules String.toLowerCase() maps I -> ı, which
            // would turn "INFO@X" into a different address than "info@x".
            assertThat(Emails.normalize("INFO@X.test")).isEqualTo("info@x.test");
        } finally {
            Locale.setDefault(original);
        }
    }
}
