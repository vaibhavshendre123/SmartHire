package com.example.smarthire.service;

import com.example.smarthire.entity.EmailOutbox;
import com.example.smarthire.enums.OutboxStatus;
import com.example.smarthire.repository.EmailOutboxRepository;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Delivers queued notifications.
 *
 * <h2>At-least-once, on purpose</h2>
 *
 * <p>The relay sends, then marks the row SENT, in one transaction. If the
 * process dies between the SMTP handshake and the commit, the row stays
 * PENDING and the message is delivered again on the next tick. That is
 * duplication.</p>
 *
 * <p>It is the right trade. A candidate receiving "you were shortlisted"
 * twice is a minor annoyance nobody will complain about; a candidate never
 * receiving it because the process crashed at the wrong instant is a missed
 * job. Exactly-once delivery would require a distributed transaction spanning
 * MySQL and an SMTP server, which is not something anyone actually has.</p>
 *
 * <h2>Concurrency</h2>
 *
 * <p>The pending query takes a {@code PESSIMISTIC_WRITE} lock, so two relay
 * instances — or a relay and a manual retry — cannot pick up the same row and
 * both send it. Without it, running more than one instance would double every
 * notification, which is the classic mistake when an outbox is moved from one
 * process to several.</p>
 *
 * <h2>Failure is recorded, not thrown</h2>
 *
 * <p>A delivery failure increments {@code attempts} and stores the error; at
 * the attempt budget the row becomes FAILED and stops being polled. Throwing
 * instead would roll back the whole tick, so one permanently bad address
 * (an account closed, a domain gone) would block every other message forever
 * behind it — head-of-line blocking on a notification queue nobody looks at.</p>
 */
@Service
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final EmailOutboxRepository outboxRepository;
    private final ObjectProvider<JavaMailSender> mailSender;

    private final boolean enabled;
    private final int batchSize;
    private final int maxAttempts;

    public OutboxRelay(EmailOutboxRepository outboxRepository,
                       ObjectProvider<JavaMailSender> mailSender,
                       @Value("${notify.enabled:false}") boolean enabled,
                       @Value("${notify.relay-batch-size:25}") int batchSize,
                       @Value("${notify.relay-max-attempts:5}") int maxAttempts) {
        this.outboxRepository = outboxRepository;
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
    }

    /**
     * One delivery tick.
     *
     * <p>{@code fixedDelay} rather than {@code fixedRate}: the delay starts
     * after the previous run finishes, so a slow SMTP server stretches the
     * interval instead of stacking overlapping ticks on top of each other.</p>
     */
    @Scheduled(fixedDelayString = "${notify.relay-interval-ms:10000}",
            initialDelayString = "${notify.relay-initial-delay-ms:15000}")
    @Transactional
    public void deliverPending() {
        if (!enabled) {
            return;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            // Rows stay PENDING on purpose: they are not lost, they are
            // waiting for a mail transport to be configured. Marking them
            // SENT here would be a lie, and FAILED would discard them.
            if (log.isDebugEnabled()) {
                log.debug("Notifications enabled but no spring.mail.* transport is configured; "
                        + "queued messages remain pending");
            }
            return;
        }

        List<EmailOutbox> pending = outboxRepository.findByStatusOldestFirst(
                OutboxStatus.PENDING, PageRequest.of(0, batchSize));
        if (pending.isEmpty()) {
            return;
        }

        int sent = 0;
        for (EmailOutbox message : pending) {
            try {
                send(sender, message);
                message.setStatus(OutboxStatus.SENT);
                message.setSentAt(LocalDateTime.now());
                message.setAttempts(message.getAttempts() + 1);
                message.setLastError(null);
                sent++;
            } catch (Exception failed) {
                recordFailure(message, failed);
            }
        }
        outboxRepository.saveAll(pending);

        if (sent > 0) {
            log.info("Outbox relay delivered {} of {} message(s)", sent, pending.size());
        }
    }

    /**
     * Attempts delivery. Any exception is handled by the caller.
     *
     * <p>Declares {@link jakarta.mail.MessagingException} because every
     * {@code MimeMessageHelper} setter throws it — an invalid address or an
     * encoding problem surfaces there, before the network is touched. It is
     * caught by the same handler as an SMTP failure, because to the relay the
     * distinction does not matter: both mean "not delivered, try again".</p>
     */
    private void send(JavaMailSender sender, EmailOutbox message) throws MessagingException {
        MimeMessage mime = sender.createMimeMessage();
        // Text-only: the helper validates the address and sets encoding, which
        // hand-rolling a MimeMessage would leave to the reader to remember.
        MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
        helper.setTo(message.getRecipient());
        helper.setSubject(message.getSubject());
        helper.setText(message.getBody(), false);
        sender.send(mime);
    }

    private void recordFailure(EmailOutbox message, Exception failed) {
        int attempts = message.getAttempts() + 1;
        message.setAttempts(attempts);
        message.setLastError(truncate(failed.getMessage() == null
                ? failed.getClass().getSimpleName() : failed.getMessage()));

        if (attempts >= maxAttempts) {
            message.setStatus(OutboxStatus.FAILED);
            log.error("Giving up on outbox message {} to {} after {} attempt(s): {}",
                    message.getId(), message.getRecipient(), attempts, message.getLastError());
        } else {
            log.warn("Outbox message {} to {} failed (attempt {} of {}): {}",
                    message.getId(), message.getRecipient(), attempts, maxAttempts,
                    message.getLastError());
        }
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 500 ? value : value.substring(0, 497) + "...";
    }
}
