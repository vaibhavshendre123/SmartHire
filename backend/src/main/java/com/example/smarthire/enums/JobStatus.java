package com.example.smarthire.enums;

import java.util.Map;
import java.util.Set;

/**
 * Lifecycle of a job posting.
 *
 * <pre>
 *   DRAFT ──▶ PUBLISHED ──▶ PAUSED ──▶ CLOSED
 *      ▲          │  ▲          │          │
 *      └──────────┘  └──────────┘          │
 *                 (unpublish)              │
 *   CLOSED ──▶ PUBLISHED  (reopen)         │
 *   CLOSED ──▶ DRAFT      (revise) ────────┘
 * </pre>
 *
 * <p>Transitions used to be unchecked: {@code PATCH /jobs/{id}/status} wrote
 * whatever value arrived, so a closed posting could be silently resurrected
 * and a draft flipped straight to CLOSED without ever being published. The
 * allowed moves are declared here once — next to the states they connect — so
 * the rule cannot drift between endpoints.</p>
 *
 * <p>Business consequences of each state:</p>
 * <ul>
 *   <li>{@code DRAFT} — invisible to the public listing and to search.</li>
 *   <li>{@code PUBLISHED} — visible and open for applications.</li>
 *   <li>{@code PAUSED} — taken off the public listing (it is not
 *       {@code PUBLISHED}), still readable by its owner, and
 *       {@code ApplicationService} refuses new applications.</li>
 *   <li>{@code CLOSED} — not visible in listings, takes no applications, but
 *       stays queryable by its owner so existing applications keep their
 *       history.</li>
 * </ul>
 *
 * <p>Setting a status to itself is permitted — a UI that re-submits the
 * current value should not be treated as an error.</p>
 */
public enum JobStatus {
    DRAFT,
    PUBLISHED,
    PAUSED,
    CLOSED;

    private static final Map<JobStatus, Set<JobStatus>> ALLOWED = Map.of(
            DRAFT, Set.of(PUBLISHED, CLOSED),
            PUBLISHED, Set.of(PAUSED, CLOSED, DRAFT),
            PAUSED, Set.of(PUBLISHED, CLOSED),
            CLOSED, Set.of(PUBLISHED, DRAFT));

    /**
     * @param target the status being moved to
     * @return {@code true} when this is a legal move (including a no-op)
     */
    public boolean canTransitionTo(JobStatus target) {
        if (target == null) {
            return false;
        }
        if (target == this) {
            return true;
        }
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }

    /** @return true when the posting takes no more applications. */
    public boolean acceptsApplications() {
        return this == PUBLISHED;
    }
}
