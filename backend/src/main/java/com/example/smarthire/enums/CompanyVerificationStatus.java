package com.example.smarthire.enums;

/**
 * How much of a company the system has actually confirmed.
 *
 * <p>This ladder is the answer to "anyone can claim to be any company". Each
 * step is a strictly stronger claim, and what a company may <i>do</i> is
 * gated on where it sits rather than on whether a recruiter filled in a form.
 * </p>
 *
 * <pre>
 *   UNVERIFIED      typed a name. Can set up a profile, cannot publish.
 *   DOMAIN_VERIFIED proved control of a company email domain. Can publish.
 *   VERIFIED        a human checked the registration certificate. Can publish.
 *   REJECTED        a human looked and said no. Cannot publish, ever, until
 *                   it is fixed and resubmitted.
 * </pre>
 *
 * <p>Stored as VARCHAR(32) rather than a native ENUM — same reasoning as
 * every other status column in this schema (see V1): adding a level must not
 * require DDL, and a missed ALTER would otherwise surface as a truncation
 * error at write time.</p>
 */
public enum CompanyVerificationStatus {

    /** Nothing has been confirmed. The default for a new company row. */
    UNVERIFIED,

    /**
     * Control of an email domain belonging to the company was proved.
     *
     * <p>This is the level that matters day-to-day: proving
     * {@code someone@acme.com} is reachable means the company exists, has a
     * domain, and someone at it chose to verify. It is not proof that the
     * legal entity is who it says it is — that is what the certificate check
     * is for — but it is far beyond "typed a name into a box", which is what
     * this feature exists to move away from.
     */
    DOMAIN_VERIFIED,

    /**
     * A human reviewed the registration document. The strongest claim here.
     *
     * <p>Reserved for the admin-review step; nothing sets it automatically.</p>
     */
    VERIFIED,

    /** Looked at and refused. Publication stays blocked until resubmitted. */
    REJECTED;

    /** True when this company may publish jobs. */
    public boolean canPublish() {
        return this == DOMAIN_VERIFIED || this == VERIFIED;
    }
}
