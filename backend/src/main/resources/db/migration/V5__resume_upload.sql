-- ===========================================================================
-- V5: resume file upload.
--
-- The profile already has resume_link (a URL to a CV hosted elsewhere). This
-- adds the ability to store the file itself, which is what most candidates
-- actually have to hand.
--
-- WHY THE FILE IS NOT IN THE DATABASE
--
-- It could be: a LONGBLOB column and a transaction that covers both the
-- metadata and the bytes. That is attractive because it is one atomic unit
-- and one backup to keep.
--
-- It is the wrong shape here anyway. A resume is written once and read rarely,
-- is never queried, joined, indexed or partially updated, and is far larger
-- than anything else in the row. Keeping it out means ordinary profile reads
-- — which happen constantly on dashboard and recommendation queries — never
-- pull megabytes through the connection pool, and the table stays compact
-- enough to fit in memory.
--
-- The trade is that the row and the file are NOT atomic: deleting the row
-- without deleting the file (or the reverse) leaves an orphan. Accepted, and
-- handled two ways — the column below records the generated filename so
-- cleanup can be done later from the database alone, and an upload that
-- replaces a previous file deletes the old one only after the new row
-- commits (see ResumeStorageService).
--
-- WHY THE STORED NAME IS GENERATED, NOT THE CLIENT'S
--
-- resume_original_name is what the user sees on download. resume_stored_name
-- is what is on disk. They are separate columns because using the client's
-- filename for the path would let a name containing "../" escape the upload
-- directory — the classic path traversal — and would make two uploads of
-- "resume.pdf" overwrite each other. A generated name has neither problem.
-- ===========================================================================

ALTER TABLE candidate_profiles
    -- Generated, opaque, and never derived from user input. The stored name
    -- is deliberately not unique across the table: it is a UUID, and adding a
    -- unique constraint would only ever fail in the one case where it already
    -- cannot collide.
    ADD COLUMN resume_stored_name    VARCHAR(120) NULL,
    -- What the candidate called it, echoed back on download. Display only.
    ADD COLUMN resume_original_name  VARCHAR(255) NULL,
    -- The browser's claim about the file. Never trusted for validation (the
    -- extension and declared type are both trivially forged); recorded so a
    -- download can set the right Content-Type.
    ADD COLUMN resume_content_type   VARCHAR(100) NULL,
    -- Enforced at upload against app.resume.max-bytes, and stored so the UI
    -- can show a size without downloading the file.
    ADD COLUMN resume_size_bytes     BIGINT       NULL,
    ADD COLUMN resume_uploaded_at    DATETIME(6)  NULL;
