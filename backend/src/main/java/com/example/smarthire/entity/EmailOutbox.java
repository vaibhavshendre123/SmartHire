package com.example.smarthire.entity;

import com.example.smarthire.enums.OutboxStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * One queued notification, written in the same transaction as the business
 * event that caused it.
 *
 * <p>See {@code V4__email_outbox.sql} for why this table exists instead of
 * calling a mail server inline. The short version: SMTP and MySQL have
 * different failure modes, and folding them into one unit of work means a
 * slow mail server can roll back a candidate's shortlisting.</p>
 *
 * <p>The row is the durable record. Losing the process between commit and
 * send costs nothing — the relay picks the row up on the next tick — whereas
 * sending inline and crashing would lose the notification permanently.</p>
 */
@Entity
@Table(name = "email_outbox",
       indexes = @Index(name = "idx_email_outbox_status_created",
                        columnList = "status, created_at"))
@Getter
@Setter
public class EmailOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String recipient;

    @Column(nullable = false)
    private String subject;

    /** Plain text body. HTML templates are a later concern. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 64)
    private OutboxStatus status = OutboxStatus.PENDING;

    /** Incremented on every attempt; compared against a max-attempts budget. */
    @Column(nullable = false)
    private Integer attempts = 0;

    /** The last delivery error, kept for diagnosis rather than shown to users. */
    @Column(length = 500)
    private String lastError;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Null until delivered. */
    private LocalDateTime sentAt;

    public EmailOutbox() {
    }

    public EmailOutbox(String recipient, String subject, String body) {
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
    }
}
