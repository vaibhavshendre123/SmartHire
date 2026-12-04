package com.example.smarthire.service;

import com.example.smarthire.entity.Application;
import com.example.smarthire.entity.EmailOutbox;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.repository.EmailOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes notification rows into the outbox, in the caller's transaction.
 *
 * <h2>The one thing that must not change</h2>
 *
 * <p>{@code Propagation.REQUIRED} (the default) is load-bearing. These inserts
 * must join the transaction that is committing the business change, because
 * the entire point of the pattern is that "application shortlisted" and
 * "queue the shortlist email" are one atomic decision. {@code REQUIRES_NEW}
 * would open a second transaction, commit it independently, and quietly
 * reintroduce exactly the problem the outbox exists to solve: a rolled-back
 * business change would leave a queued email behind, and the email would be
 * sent for something that never happened.</p>
 *
 * <p>Nothing here touches a mail server. That is
 * {@link OutboxRelay}'s job, on its own schedule.</p>
 */
@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final EmailOutboxRepository outboxRepository;
    private final boolean enabled;

    public EmailNotificationService(EmailOutboxRepository outboxRepository,
                                    @Value("${notify.enabled:false}") boolean enabled) {
        this.outboxRepository = outboxRepository;
        this.enabled = enabled;
    }

    /**
     * Queues an arbitrary notification.
     *
     * <p>The general-purpose path for anything that is not an application
     * event — company verification codes today, password resets whenever they
     * arrive. It exists so those callers get the same guarantees the
     * application events get: the row joins the caller's transaction, and it
     * is never written at all when notifications are switched off.</p>
     *
     * <p>Anything queued here is user-visible text, so the caller is
     * responsible for not putting secrets in the subject: outbox rows are
     * readable by anyone with database access, which is precisely why the
     * verification code itself is hashed before it is stored anywhere.</p>
     */
    @Transactional
    public void notify(String recipient, String subject, String body) {
        enqueue(recipient, subject, body);
    }

    /**
     * Queues "a candidate applied to your posting" for the owning recruiter.
     *
     * <p>Deliberately tolerant of a missing recruiter email: a posting with a
     * broken owner relationship should not fail the candidate's application.
     * The application is the business event; the email is a convenience.</p>
     */
    @Transactional
    public void onApplicationReceived(Application application) {
        String recruiterEmail = application.getJob() == null
                || application.getJob().getRecruiter() == null
                || application.getJob().getRecruiter().getUser() == null
                ? null : application.getJob().getRecruiter().getUser().getEmail();

        if (recruiterEmail == null || recruiterEmail.isBlank()) {
            log.warn("No recruiter email for job {}; application {} has no notification recipient",
                    application.getJob() != null ? application.getJob().getId() : null,
                    application.getId());
            return;
        }

        String jobTitle = application.getJob().getTitle();
        String candidate = application.getCandidate() != null
                && application.getCandidate().getFullName() != null
                ? application.getCandidate().getFullName()
                : "A candidate";

        enqueue(recruiterEmail,
                "New applicant for " + jobTitle,
                """
                Hi,

                %s applied to "%s".

                Match score: %s
                View all applicants in your SmartHire dashboard.

                — SmartHire
                """.formatted(candidate, jobTitle, describeScore(application.getMatchScore())));
    }

    /**
     * Queues "your application moved" for the candidate.
     *
     * <p>Only real transitions are queued — the service layer already rejects
     * an unchanged status as an invalid move, but guarding here means a future
     * caller that sets the same status twice cannot spam the outbox.</p>
     */
    @Transactional
    public void onApplicationStatusChanged(Application application, ApplicationStatus previous) {
        ApplicationStatus next = application.getStatus();
        if (next == null || next == previous) {
            return;
        }

        String recipient = application.getCandidate() == null
                || application.getCandidate().getUser() == null
                ? null : application.getCandidate().getUser().getEmail();
        if (recipient == null || recipient.isBlank()) {
            log.warn("Application {} changed to {} but has no candidate email",
                    application.getId(), next);
            return;
        }

        String jobTitle = application.getJob() != null ? application.getJob().getTitle() : "a role";
        enqueue(recipient,
                "Your application to " + jobTitle + " is now " + humanStatus(next),
                """
                Hi,

                Your application to "%s" has moved from %s to %s.

                %s
                — SmartHire
                """.formatted(jobTitle, humanStatus(previous), humanStatus(next), guidanceFor(next)));
    }

    /**
     * Saves the row. Small enough to keep separate so the reason it must join
     * the caller's transaction is stated in exactly one place.
     *
     * <p>Guarded here rather than in the relay: when notifications are off,
     * nothing should be written at all. Gating only the relay would leave the
     * table growing forever with rows nobody will ever send, which is a
     * slow-motion leak that only shows up after a few months.</p>
     */
    private void enqueue(String recipient, String subject, String body) {
        if (!enabled) {
            log.debug("Notifications disabled; suppressed '{}'", subject);
            return;
        }
        outboxRepository.save(new EmailOutbox(recipient, subject, body));
    }

    private String describeScore(Integer score) {
        return score == null ? "not scored yet" : score + "/100";
    }

    /**
     * Human labels for the machine status, and a little guidance where it
     * helps. Kept in the service rather than the enum because this is
     * presentation text about a specific email, not a property of the state.
     */
    private String humanStatus(ApplicationStatus status) {
        return switch (status) {
            case APPLIED -> "Applied";
            case SHORTLISTED -> "Shortlisted";
            case REJECTED -> "Not selected";
            case OFFERED -> "Offer";
        };
    }

    private String guidanceFor(ApplicationStatus status) {
        return switch (status) {
            case SHORTLISTED -> "The recruiter wants to take your application further — "
                    + "keep an eye on your inbox for next steps.";
            case OFFERED -> "Congratulations! The recruiter has made you an offer.";
            case REJECTED -> "This one wasn't a fit. Keep applying — new roles are posted daily.";
            case APPLIED -> "Your application is with the recruiter.";
        };
    }
}
