package com.example.smarthire.enums;

import java.util.Map;
import java.util.Set;

/**
 * Lifecycle of a job application.
 *
 * <pre>
 *   APPLIED ──▶ SHORTLISTED ──▶ OFFERED ──▶ REJECTED (declined)
 *      │             │
 *      └─────────────┴────────────▶ REJECTED
 * </pre>
 *
 * <p>Transitions were previously unrestricted: any status could be set to any
 * other, including jumping straight from {@code APPLIED} to {@code OFFERED}
 * or rewinding an {@code OFFERED} back to {@code APPLIED}. The allowed moves
 * are declared here once so the rule cannot drift between endpoints.</p>
 *
 * <p>Setting a status to itself is permitted — a UI that re-submits the
 * current value should not be treated as an error.</p>
 */
public enum ApplicationStatus {
    APPLIED,
    SHORTLISTED,
    REJECTED,
    OFFERED;

    private static final Map<ApplicationStatus, Set<ApplicationStatus>> ALLOWED =
            Map.of(
                    APPLIED, Set.of(SHORTLISTED, REJECTED),
                    SHORTLISTED, Set.of(OFFERED, REJECTED),
                    OFFERED, Set.of(REJECTED),
                    REJECTED, Set.of()
            );

    /**
     * @param target the status being moved to
     * @return {@code true} when this is a legal move (including a no-op)
     */
    public boolean canTransitionTo(ApplicationStatus target) {
        if (target == null) {
            return false;
        }
        if (target == this) {
            return true;
        }
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }

    /** @return true once an application reaches a state it cannot leave. */
    public boolean isTerminal() {
        return ALLOWED.getOrDefault(this, Set.of()).isEmpty();
    }
}
