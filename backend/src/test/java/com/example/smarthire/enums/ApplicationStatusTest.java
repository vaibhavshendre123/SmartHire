package com.example.smarthire.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Table of legal and illegal application status transitions.
 *
 * <p>The rule lives on the enum so there is exactly one definition to keep in
 * step with the product; these tests pin it down so a future edit cannot
 * silently re-open a terminal state.</p>
 */
class ApplicationStatusTest {

    @ParameterizedTest
    @CsvSource({
            "APPLIED,     SHORTLISTED, true",
            "APPLIED,     REJECTED,    true",
            "APPLIED,     APPLIED,     true",
            "SHORTLISTED, OFFERED,     true",
            "SHORTLISTED, REJECTED,    true",
            "SHORTLISTED, SHORTLISTED, true",
            "OFFERED,     REJECTED,    true",
            "OFFERED,     OFFERED,     true",
            "REJECTED,    REJECTED,    true",
            "APPLIED,     OFFERED,     false",
            "SHORTLISTED, APPLIED,     false",
            "OFFERED,     APPLIED,     false",
            "OFFERED,     SHORTLISTED, false",
            "REJECTED,    APPLIED,     false",
            "REJECTED,    SHORTLISTED, false",
            "REJECTED,    OFFERED,     false"
    })
    @DisplayName("only the declared transitions are allowed")
    void transitions(ApplicationStatus from, ApplicationStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    @DisplayName("a null target is never allowed")
    void nullTargetRejected() {
        assertThat(ApplicationStatus.APPLIED.canTransitionTo(null)).isFalse();
    }

    @Test
    @DisplayName("REJECTED is terminal; OFFERED only lets a rejection through")
    void terminalStates() {
        assertThat(ApplicationStatus.REJECTED.isTerminal()).isTrue();
        assertThat(ApplicationStatus.OFFERED.isTerminal()).isFalse();
        assertThat(ApplicationStatus.APPLIED.isTerminal()).isFalse();
        assertThat(ApplicationStatus.SHORTLISTED.isTerminal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ApplicationStatus.class)
    @DisplayName("every status can reach itself, so a UI re-submitting is not an error")
    void selfTransitionAlwaysAllowed(ApplicationStatus status) {
        assertThat(status.canTransitionTo(status)).isTrue();
    }
}
