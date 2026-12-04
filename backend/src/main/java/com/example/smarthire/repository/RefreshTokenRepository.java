package com.example.smarthire.repository;

import com.example.smarthire.entity.RefreshToken;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Access to server-side refresh sessions.
 *
 * <p>Every read here is by {@code token_hash} — the raw token is never
 * persisted, so the hash is the only handle a session has. That lookup is an
 * indexed equality match, not a scan, because {@code token_hash} is unique in
 * the schema.</p>
 *
 * <p>The mutating methods are {@code @Transactional} individually rather than
 * at the class level. Rotation is a read-then-write across two rows (revoke
 * the old, insert the new), and the caller wraps that pair in its own
 * transaction; making every repository method transactional would nest
 * silently and hide the fact that the caller owns the boundary.</p>
 */
@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * Finds a session by the SHA-256 hash of its token.
     *
     * <p>Returns the row whether or not it is still usable — callers need to
     * distinguish "revoked" from "expired" so they can log the difference and
     * react to replay. Filtering here would collapse both cases into
     * {@code empty}, which is exactly the distinction worth keeping.</p>
     *
     * @param tokenHash SHA-256 hex of the presented refresh token
     */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Marks a session revoked, if it is still live.
     *
     * <p>Writes {@code revoked_at} rather than deleting the row: the row then
     * remains as an audit record that the session existed. The {@code WHERE
     * revoked_at IS NULL} clause makes the update idempotent, so a replayed
     * logout — or two concurrent refreshes racing to revoke the same token —
     * cannot report success twice or overwrite the original revocation
     * timestamp.</p>
     *
     * <p>A return of {@code 0} means the session was already revoked, which is
     * the signal to treat a refresh attempt as a replay.</p>
     *
     * @return the number of rows updated: 1 if this call revoked it, 0 if it
     *         was already revoked
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("update RefreshToken t set t.revokedAt = :now "
            + "where t.tokenHash = :tokenHash and t.revokedAt is null")
    int revokeIfLive(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);

    /**
     * Revokes every live session belonging to a user.
     *
     * <p>This is the "password changed" path. A password change invalidates
     * all sessions deliberately, because a user changing their password has
     * usually just discovered that something is wrong.</p>
     *
     * @return the number of sessions revoked, for logging and for telling the
     *         user how many other devices were signed out
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("update RefreshToken t set t.revokedAt = :now "
            + "where t.user.id = :userId and t.revokedAt is null")
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    /**
     * Deletes sessions that aged out before the given instant.
     *
     * <p>An expired session cannot be used, so unlike a revoked one it holds
     * no audit value beyond its expiry — deleting it is what stops the table
     * growing without bound. The cutoff is injected rather than computed here
     * so the caller controls retention, and so the test can pass a fixed
     * instant instead of asserting against wall-clock time.</p>
     *
     * <p>Revoked-but-unexpired rows are deliberately left alone: those are the
     * audit trail, and they are swept by the same rule once they expire.</p>
     *
     * @return the number of rows deleted
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("delete from RefreshToken t where t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") LocalDateTime cutoff);
}
