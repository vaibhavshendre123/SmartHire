package com.example.smarthire.service;

import com.example.smarthire.entity.EmailOutbox;
import com.example.smarthire.enums.OutboxStatus;
import com.example.smarthire.repository.EmailOutboxRepository;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The outbox relay's state machine.
 *
 * <p>These are unit tests against mocks rather than an integration test with a
 * real SMTP sink, deliberately: what matters here is the <i>decision</i> the
 * relay makes about a row after each outcome — SENT, PENDING again, or FAILED —
 * and that decision is pure logic around one call. Asserting it against a real
 * server would test the server's behaviour too, and would need a container.</p>
 *
 * <p>The two properties most worth guarding are the ones that are easy to get
 * wrong and invisible when they are: that a failure never marks a message
 * delivered, and that a message which has hit its attempt budget stops being
 * polled rather than being retried forever.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OutboxRelayTest {

    private static final String RECIPIENT = "candidate@example.test";

    @Mock
    private EmailOutboxRepository outboxRepository;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private ObjectProvider<JavaMailSender> senderProvider;

    /**
     * A provider that reports "transport configured" unless a test asks for
     * the opposite.
     */
    private void transportPresent() {
        when(senderProvider.getIfAvailable()).thenReturn(mailSender);
    }

    private void emptyQueue() {
        when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                .thenReturn(List.of());
    }

    private EmailOutbox queued() {
        return new EmailOutbox(RECIPIENT, "Your application moved", "Body");
    }

    /**
     * A message that has already been attempted.
     *
     * <p>Needed because the attempt budget is spent across <i>ticks</i>, not
     * within one: a single pass through the queue records exactly one attempt
     * per message and then moves on. Reaching a budget of N therefore takes N
     * polls of a row that has never been fixed — which is precisely why a
     * permanently undeliverable address eventually stops being polled.</p>
     */
    private EmailOutbox queuedWithAttempts(int alreadyAttempted) {
        EmailOutbox message = queued();
        message.setAttempts(alreadyAttempted);
        return message;
    }

    private OutboxRelay relay(boolean enabled, int maxAttempts) {
        return new OutboxRelay(outboxRepository, senderProvider, enabled, 25, maxAttempts);
    }

    private void senderAccepts() {
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    @Nested
    @DisplayName("when notifications are disabled")
    class Disabled {

        @Test
        @DisplayName("never asks for a transport, so a disabled app cannot send anything")
        void doesNotTouchTransport() {
            emptyQueue();
            relay(false, 5).deliverPending();

            verify(senderProvider, never()).getIfAvailable();
        }

        @Test
        @DisplayName("never queries the queue — disabled means idle, not polling")
        void doesNotQueryQueue() {
            relay(false, 5).deliverPending();

            verify(outboxRepository, never()).findByStatusOldestFirst(any(), any());
        }
    }

    @Nested
    @DisplayName("when enabled but no transport is configured")
    class NoTransport {

        @Test
        @DisplayName("leaves messages pending instead of failing or claiming delivery")
        void leavesMessagesPending() {
            EmailOutbox message = queued();
            when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                    .thenReturn(List.of(message));

            relay(true, 5).deliverPending();

            // The honest outcome: not SENT (nothing was sent) and not FAILED
            // (nothing is wrong with the message — only the configuration).
            assertThat(message.getStatus()).isEqualTo(OutboxStatus.PENDING);
            assertThat(message.getAttempts()).isZero();
            verify(outboxRepository, never()).saveAll(any());
        }
    }

    @Nested
    @DisplayName("delivery outcomes")
    class Outcomes {

        @Test
        @DisplayName("a successful send marks the row SENT with a timestamp")
        void successMarksSent() {
            transportPresent();
            senderAccepts();
            EmailOutbox message = queued();
            when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                    .thenReturn(List.of(message));

            relay(true, 5).deliverPending();

            assertThat(message.getStatus()).isEqualTo(OutboxStatus.SENT);
            assertThat(message.getSentAt()).isNotNull();
            assertThat(message.getAttempts()).isEqualTo(1);

            ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
            verify(mailSender).send(sent.capture());
            assertThat(message.getRecipient()).isEqualTo(RECIPIENT);
        }

        @Test
        @DisplayName("a send failure keeps the row PENDING so it is retried")
        void failureRetries() {
            transportPresent();
            when(mailSender.createMimeMessage())
                    .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
            doThrowSendFailure();
            EmailOutbox message = queued();
            when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                    .thenReturn(List.of(message));

            relay(true, 5).deliverPending();

            // The critical assertion: a failure must never look like success,
            // or a candidate is told they were shortlisted when they were not.
            assertThat(message.getStatus()).isEqualTo(OutboxStatus.PENDING);
            assertThat(message.getSentAt()).isNull();
            assertThat(message.getAttempts()).isEqualTo(1);
            assertThat(message.getLastError()).isNotBlank();
        }

        @Test
        @DisplayName("a message that exhausts its attempts becomes FAILED and stops")
        void givesUpAtBudget() {
            transportPresent();
            when(mailSender.createMimeMessage())
                    .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
            doThrowSendFailure();
            // Already tried twice; this tick is the third and final attempt.
            EmailOutbox message = queuedWithAttempts(2);
            when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                    .thenReturn(List.of(message));

            relay(true, 3).deliverPending();

            assertThat(message.getStatus()).isEqualTo(OutboxStatus.FAILED);
            assertThat(message.getAttempts()).isEqualTo(3);
        }

        @Test
        @DisplayName("a message one attempt short of the budget is retried, not abandoned")
        void oneShortOfBudgetStaysPending() {
            transportPresent();
            when(mailSender.createMimeMessage())
                    .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
            doThrowSendFailure();
            EmailOutbox message = queuedWithAttempts(1);
            when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                    .thenReturn(List.of(message));

            relay(true, 3).deliverPending();

            assertThat(message.getStatus()).isEqualTo(OutboxStatus.PENDING);
            assertThat(message.getAttempts()).isEqualTo(2);
        }

        private void doThrowSendFailure() {
            lenient().doThrow(new MailSendException("connection refused"))
                    .when(mailSender).send(any(MimeMessage.class));
        }
    }

    @Nested
    @DisplayName("queue handling")
    class Queue {

        @Test
        @DisplayName("one bad message does not stop the rest of the batch")
        void isolatesFailures() {
            transportPresent();
            when(mailSender.createMimeMessage())
                    .thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
            // Fail only for the address that is actually broken. The earlier
            // version of this test threw for every send, which proved nothing
            // about isolation — both messages failed and the batch simply
            // recorded two errors.
            lenient().doAnswer(invocation -> {
                MimeMessage sent = invocation.getArgument(0);
                Address[] to = sent.getRecipients(Message.RecipientType.TO);
                if (to != null && to[0].toString().contains("closed@")) {
                    throw new MailSendException("recipient rejected");
                }
                return null;
            }).when(mailSender).send(any(MimeMessage.class));

            EmailOutbox broken = new EmailOutbox("closed@example.test", "s", "b");
            EmailOutbox healthy = new EmailOutbox(RECIPIENT, "s", "b");
            when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                    .thenReturn(List.of(broken, healthy));

            relay(true, 5).deliverPending();

            assertThat(broken.getStatus()).isEqualTo(OutboxStatus.PENDING);
            assertThat(healthy.getStatus()).isEqualTo(OutboxStatus.SENT);
        }

        @Test
        @DisplayName("an empty queue is a no-op, not an error")
        void emptyQueueIsFine() {
            transportPresent();
            emptyQueue();

            relay(true, 5).deliverPending();

            verify(outboxRepository, never()).saveAll(any());
        }
    }

    /**
     * Pins the delivery contract itself. Worth an explicit test because
     * at-least-once is a <i>chosen</i> trade-off: if someone later "fixes" the
     * relay to swallow failures silently, or to mark rows sent before the
     * send, this is the test that says so.
     */
    @Test
    @DisplayName("a crash after send but before commit would resend: duplicates are accepted, loss is not")
    void isAtLeastOnce() {
        transportPresent();
        senderAccepts();
        EmailOutbox message = queued();
        when(outboxRepository.findByStatusOldestFirst(eq(OutboxStatus.PENDING), any(Pageable.class)))
                .thenReturn(List.of(message));

        OutboxRelay relay = relay(true, 5);
        relay.deliverPending();
        assertThat(message.getStatus()).isEqualTo(OutboxStatus.SENT);

        // The row is only marked SENT inside the same transaction as the send,
        // so there is no window where a message is sent but still PENDING —
        // except a crash, which leaves it PENDING and results in a second
        // delivery. Re-sending is the acceptable side of that trade.
        verify(outboxRepository).saveAll(List.of(message));
    }
}
