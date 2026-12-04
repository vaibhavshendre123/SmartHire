package com.example.smarthire.service;

import com.example.smarthire.entity.Application;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.EmailOutbox;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.repository.EmailOutboxRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The write half of the transactional outbox.
 *
 * <p>The important assertions here are about <i>annotations</i>, which sounds
 * like testing the framework. It is not: propagation is the entire mechanism.
 * If any of these methods were ever changed to {@code REQUIRES_NEW}, the
 * notification would commit on its own, survive a rollback of the business
 * change, and email a candidate about an application that never happened —
 * with nothing failing and no test noticing. Pinning it makes that change a
 * deliberate, visible one.</p>
 */
@ExtendWith(MockitoExtension.class)
class EmailNotificationServiceTest {

    @Mock
    private EmailOutboxRepository outboxRepository;

    private EmailNotificationService service(boolean enabled) {
        return new EmailNotificationService(outboxRepository, enabled);
    }

    private Application application(String recruiterEmail, String candidateEmail) {
        User recruiterUser = new User();
        recruiterUser.setEmail(recruiterEmail);
        RecruiterProfile recruiter = new RecruiterProfile();
        recruiter.setUser(recruiterUser);

        Job job = new Job();
        job.setTitle("Backend Engineer");
        job.setRecruiter(recruiter);

        User candidateUser = new User();
        candidateUser.setEmail(candidateEmail);
        CandidateProfile candidate = new CandidateProfile();
        candidate.setUser(candidateUser);
        candidate.setFullName("Asha Patel");

        Application application = new Application();
        application.setId(7L);
        application.setJob(job);
        application.setCandidate(candidate);
        application.setStatus(ApplicationStatus.APPLIED);
        application.setMatchScore(82);
        return application;
    }

    @Test
    @DisplayName("enqueue must JOIN the caller's transaction, not open its own")
    void propagationIsRequired() throws Exception {
        // REQUIRED, not REQUIRES_NEW: see the class javadoc for why. A second
        // transaction would commit independently of the business change.
        Method onReceived = EmailNotificationService.class
                .getMethod("onApplicationReceived", Application.class);
        Method onStatusChanged = EmailNotificationService.class
                .getMethod("onApplicationStatusChanged", Application.class, ApplicationStatus.class);

        for (Method method : new Method[] {onReceived, onStatusChanged}) {
            Transactional tx = method.getAnnotation(Transactional.class);
            assertThat(tx).as("%s is transactional", method.getName()).isNotNull();
            assertThat(tx.propagation())
                    .as("%s propagation", method.getName())
                    .isEqualTo(Propagation.REQUIRED);
        }
    }

    @Test
    @DisplayName("an application queues one email addressed to the recruiter")
    void queuesRecruiterNotification() {
        service(true).onApplicationReceived(
                application("recruiter@acme.test", "asha@example.test"));

        ArgumentCaptor<EmailOutbox> queued = ArgumentCaptor.forClass(EmailOutbox.class);
        verify(outboxRepository).save(queued.capture());

        assertThat(queued.getValue().getRecipient()).isEqualTo("recruiter@acme.test");
        assertThat(queued.getValue().getSubject()).contains("Backend Engineer");
        assertThat(queued.getValue().getStatus().name()).isEqualTo("PENDING");
        // Score appears in the body, not just "you got an applicant".
        assertThat(queued.getValue().getBody()).contains("82/100");
    }

    @Test
    @DisplayName("a posting with no recruiter email does not fail the application")
    void toleratesMissingRecipient() {
        // The application is the business event; the email is a courtesy.
        // Throwing here would turn a data-quality problem into a failed apply.
        service(true).onApplicationReceived(
                application(null, "asha@example.test"));

        verify(outboxRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("notifications off means nothing is written at all")
    void disabledWritesNothing() {
        service(false).onApplicationReceived(
                application("recruiter@acme.test", "asha@example.test"));

        verify(outboxRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("a real transition queues one email to the candidate")
    void queuesCandidateOnTransition() {
        Application application = application("recruiter@acme.test", "asha@example.test");
        application.setStatus(ApplicationStatus.SHORTLISTED);

        service(true).onApplicationStatusChanged(application, ApplicationStatus.APPLIED);

        ArgumentCaptor<EmailOutbox> queued = ArgumentCaptor.forClass(EmailOutbox.class);
        verify(outboxRepository).save(queued.capture());
        assertThat(queued.getValue().getRecipient()).isEqualTo("asha@example.test");
        assertThat(queued.getValue().getSubject()).contains("Backend Engineer");
        assertThat(queued.getValue().getSubject()).contains("Shortlisted");
    }

    @Test
    @DisplayName("an unchanged status queues nothing, so a retry cannot spam the candidate")
    void ignoresNoOpTransition() {
        Application application = application("recruiter@acme.test", "asha@example.test");

        service(true).onApplicationStatusChanged(application, ApplicationStatus.APPLIED);

        verify(outboxRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
