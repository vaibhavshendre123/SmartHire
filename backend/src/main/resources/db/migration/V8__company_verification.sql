-- ===========================================================================
-- V8: company domain verification codes.
--
-- WHAT THIS PROVES
--
-- Sending a code to somebody@acme.com and requiring it back proves that
-- mailbox exists and that a human with access to it chose to verify this
-- company. That is a much weaker claim than "this legal entity is real" —
-- and a much stronger one than "typed acme.com into a box", which is what
-- the field used to be worth. It is the difference that makes the gate worth
-- having, without pretending to be the certificate review that comes next.
--
-- WHY THE CODE IS HASHED
--
-- The code is never stored in the clear. If this table leaks, an attacker
-- with the codes could verify companies of their own; with only hashes, the
-- leak tells them nothing they can use. Codes are short and low-entropy, so
-- a plain SHA-256 is enough — they are single-use and expire in minutes, so
-- there is no meaningful offline-guessing window to defend.
--
-- WHY ATTEMPTS ARE COUNTED
--
-- Without a budget, a six-digit code is brute-forceable in an hour of
-- requests. With one, an attacker gets a handful of guesses per code and
-- then has to start over — which means sending a fresh email each time, and
-- the mailbox owner can see it happening.
-- ===========================================================================

CREATE TABLE company_verification_codes (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    company_id     BIGINT       NOT NULL,

    -- SHA-256 of the code, hex encoded. Never the code itself.
    code_hash      CHAR(64)     NOT NULL,

    -- The address the code was sent to. Kept so a second request can say
    -- "we sent a new code to a...@acme.com" without the user having to
    -- remember which address they used, and so a reviewer can see what was
    -- actually proved.
    sent_to        VARCHAR(255) NOT NULL,

    -- Codes are short-lived on purpose. A code that outlives the session it
    -- was issued for is a standing invitation.
    expires_at     DATETIME(6)  NOT NULL,
    attempts       INT          NOT NULL DEFAULT 0,
    verified_at    DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_verification_company
        FOREIGN KEY (company_id) REFERENCES companies (id)
        ON DELETE CASCADE
) ENGINE = InnoDB;

-- The relay of this flow: "the newest unspent code for this company", which
-- is the only lookup it ever performs.
CREATE INDEX idx_verification_company_created
    ON company_verification_codes (company_id, created_at);

-- The relay's query, for "is this company's latest code still valid".
CREATE INDEX idx_verification_company_unverified
    ON company_verification_codes (company_id, verified_at);
