-- ===========================================================================
-- V2: server-side refresh sessions.
--
-- Why this exists
--
-- Access tokens are stateless JWTs. That is fast and requires no session
-- table, but it means a token that is stolen (from localStorage, a log, a
-- proxy) cannot be revoked before it expires. The old lifetime was 10 hours,
-- so a leak went uncontained for 10 hours, and changing a password did not
-- invalidate tokens already issued - a user who changed their password after
-- a breach stayed breached.
--
-- The fix is the standard split: a short-lived access token (the JWT, still
-- stateless) plus a long-lived refresh token that is stored server-side and
-- can be revoked. Rotation makes theft self-limiting: every refresh mints a
-- new token and invalidates the one used, so a refresh token is single-use
-- and a replay of a stolen one fails.
--
-- This table is the server-side half. It holds only what is needed to revoke
-- and audit sessions - never a password, and never the access token, which is
-- derivable from the JWT itself.
--
-- On revocation
--
-- Deleting a row invalidates that session immediately, which is what makes
-- "log out" and "password changed" actually mean something. The row is also
-- the audit trail: user_id + created_at answers "which sessions does this
-- account have open?".
--
-- The access token's own lifetime stays configurable via JWT_EXPIRATION_MS;
-- see jwt.refresh-expiration-ms for the refresh side.
-- ===========================================================================

CREATE TABLE refresh_tokens (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    -- SHA-256 of the refresh token. The raw token goes to the client and is
    -- never persisted: a database dump then yields nothing usable, because
    -- reversing it would require breaking SHA-256.
    token_hash  VARCHAR(64)  NOT NULL,
    -- When this token stops being renewable. Distinct from revoked_at: a
    -- session can lapse from age long before anyone revokes it.
    expires_at  DATETIME(6)  NOT NULL,
    -- Set when the session is ended deliberately (logout, password change,
    -- rotation-during-theft detection). NULL means the session is live.
    revoked_at  DATETIME(6)  NULL,
    created_at  DATETIME(6)  NULL,
    user_id     BIGINT       NOT NULL,

    PRIMARY KEY (id),

    -- Rotation looks a token up by hash on every refresh, and revocation
    -- sweeps filter on user_id. Both are point lookups, not scans.
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),

    -- NO ACTION, matching every other foreign key in this schema (jobs,
    -- applications, both profile tables): deletes are refused by the database
    -- rather than silently pulling rows from other tables.
    --
    -- Deliberately NOT ON DELETE CASCADE. Hibernate is the only writer here,
    -- so a cascading delete would be attempted through an in-JVM cascade that
    -- does not exist -- the repository has no such operation -- and a raw
    -- DELETE would delete this row in MySQL while leaving Hibernate's session
    -- cache holding a stale entity.
    --
    -- Deleting a user is an administrative action that does not exist in the
    -- API. When it is built, it must go through a service that revokes and
    -- deletes sessions explicitly, in a transaction, so both sides agree.
    CONSTRAINT fk_refresh_tokens_user
        FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB;

-- The expiry sweep runs on every startup and periodically afterwards, so it
-- needs the index to avoid a full table read as sessions accumulate.
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

-- The "list this user's sessions" query reads by user and filters out
-- already-revoked rows.
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id, revoked_at);
