package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A server-side record of one refresh session.
 *
 * <h2>Why server-side at all</h2>
 *
 * <p>An access token cannot be revoked before it expires — it is a signed
 * JWT, and every instance can validate it with no shared state. That is the
 * right trade for the access token (fast, stateless), but it means a stolen
 * token lives until {@code JWT_ACCESS_EXPIRATION_MS}. This table is the revocable
 * half: the access token stays short-lived, and this row is what lets a
 * session be ended deliberately — logout, password change, or theft.</p>
 *
 * <h2>What is stored, and what is deliberately not</h2>
 *
 * <p>Only the <b>SHA-256 hash</b> of the token is persisted. The raw token is
 * returned to the client exactly once, at issue. Storing the raw value would
 * turn a database dump into a set of working credentials; storing a hash
 * means the dump is useless without breaking SHA-256. Lookup is by hash,
 * which is why {@code token_hash} is unique — it is the identity of the
 * session, and finding a session is an indexed equality match.</p>
 *
 * <p>The access token is not stored either. It carries its own signature and
 * claims; this row is purely a revocation and audit record.</p>
 *
 * <h2>Lifecycle</h2>
 *
 * <p>A session ends in two independent ways, and both matter:</p>
 * <ul>
 *   <li>{@link #expiresAt} — the session aged out. Set at issue and never
 *       touched, so a session cannot be kept alive by refreshing it
 *       indefinitely.</li>
 *   <li>{@link #revokedAt} — someone ended it deliberately. {@code null} means
 *       live. Rotation writes here rather than deleting the row, so the row
 *       survives as an audit trail: it still answers "this account had a
 *       session open at that time", which is the question a breach
 *       investigation asks.</li>
 * </ul>
 *
 * <p>The foreign key is {@code NO ACTION}, matching every other foreign key in
 * this schema: the database refuses a delete that would orphan a session,
 * rather than silently pulling rows from another table. Deleting a user is an
 * administrative action the API does not expose; when it is built it must
 * revoke and delete sessions explicitly, in one transaction, so the database
 * and Hibernate's session cache cannot disagree.</p>
 */
@Entity
@Table(name = "refresh_tokens",
       uniqueConstraints = @UniqueConstraint(name = "uk_refresh_tokens_hash", columnNames = "token_hash"),
       indexes = {
           @Index(name = "idx_refresh_tokens_expires", columnList = "expires_at"),
           @Index(name = "idx_refresh_tokens_user", columnList = "user_id, revoked_at")
       })
@Getter
@Setter
public class RefreshToken {

    /**
     * Surrogate primary key, matching every other entity in this project.
     *
     * <p>{@code token_hash} is the <i>natural</i> identity of a session and is
     * unique, but it is deliberately not the primary key: a primary key is
     * referenced by other rows and appears in indexes, whereas a credential's
     * hash should appear in as few places as possible. Nothing references
     * this table, so a surrogate key costs one column and keeps the credential
     * out of the key structure.</p>
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * SHA-256 hex of the token, 64 characters. Unique: it is the identity of
     * the session, so two rows can never share one.
     */
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    /**
     * When this session stops being renewable. Fixed at issue — refreshing
     * mints a new row with a new deadline rather than extending this one, so
     * an attacker who holds a stolen token cannot renew it forever.
     */
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    /**
     * When the session was ended deliberately. {@code null} means live.
     *
     * <p>Written rather than deleting the row, so the row remains as an audit
     * record of a session that existed.</p>
     */
    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    /** The account this session belongs to. Refuses deletion of a user who still has sessions. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * A session is usable when it has not been revoked and has not aged out.
     *
     * <p>Both conditions are checked together on purpose: revoking a session
     * that has also expired is still a revocation, and reporting either as
     * "expired" would tell a caller which of the two happened.</p>
     *
     * @param now the current time, injected so this stays a pure predicate
     * @return {@code true} when the session may be used to mint an access token
     */
    public boolean isUsableAt(LocalDateTime now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }
}
