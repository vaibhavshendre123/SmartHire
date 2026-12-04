-- ===========================================================================
-- V4: email outbox (transactional outbox pattern).
--
-- WHY NOT JUST SEND MAIL INLINE
--
-- The tempting version is: change the application's status, then call
-- JavaMailSender in the same request. That couples two systems with
-- different failure modes into one transaction:
--
--   * SMTP times out -> the transaction rolls back and the candidate's
--     shortlisting is undone because an email server was slow.
--   * The transaction commits, then the process dies before the send ->
--     the notification is silently lost forever.
--
-- Either way something unrelated to the database decides whether business
-- state is correct. That is the definition of a distributed transaction
-- problem, and the transactional outbox is the standard answer without one.
--
-- HOW IT WORKS HERE
--
--   1. The business change and an INSERT into this table happen in the SAME
--      local transaction. Either both are visible or neither is — so a
--      committed status change always has its notification row, and a rolled
--      back one never does.
--   2. A separate relay (@see OutboxRelay) polls PENDING rows and delivers
--      them, marking each SENT or incrementing its attempt count.
--
-- The relay is at-least-once: if it crashes after sending but before marking
-- SENT, the message is sent twice. That is the correct trade for
-- notifications — a duplicate "you were shortlisted" is a nuisance, while a
-- lost one is a candidate never learning they got the job. Exactly-once
-- would require a distributed transaction with the SMTP server, which does
-- not exist.
--
-- WHY POLLING
--
-- A scheduled SELECT ... LIMIT is boring and it works. Spring's
-- @Scheduled(fixedDelay) does not need an external broker, and for a
-- recruitment site's notification volume there is no case where a queue pays
-- for itself.
-- ===========================================================================

CREATE TABLE email_outbox (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    -- NULL until the relay picks it up: this is the "am I sent?" state.
    sent_at      DATETIME(6)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    recipient    VARCHAR(255) NOT NULL,
    subject      VARCHAR(255) NOT NULL,
    body         TEXT         NOT NULL,
    -- PENDING | SENT | FAILED. VARCHAR, not ENUM: see V1 for why every
    -- status column in this schema is VARCHAR(64).
    status       VARCHAR(64)  NOT NULL,
    -- Incremented per attempt, so a message that can never be delivered is
    -- visible as FAILED instead of retrying until the table is unbounded.
    attempts     INT          NOT NULL DEFAULT 0,
    -- Why the last attempt failed. Logged rather than thrown at the user.
    last_error   VARCHAR(500) NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

-- The relay's query: status = PENDING ordered by creation. A composite index
-- puts the filter and the ordering in one structure, so the poll does not
-- sort the whole table on every tick.
--
-- No unique constraint on this table, deliberately. Two notifications with
-- the same recipient, subject and timestamp would be indistinguishable to the
-- reader and identical in meaning — a UNIQUE index there would only ever
-- reject a real event that happened to collide, and the "duplicate" it
-- prevents is a message nobody could tell apart from the first anyway.
CREATE INDEX idx_email_outbox_status_created ON email_outbox (status, created_at);
