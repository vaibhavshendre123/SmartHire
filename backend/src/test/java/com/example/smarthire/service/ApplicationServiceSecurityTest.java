package com.example.smarthire.service;

import com.example.smarthire.dto.response.ApplicationResponse;
import com.example.smarthire.dto.response.MatchResult;
import com.example.smarthire.entity.Application;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.InvalidTransitionException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.ApplicationRepository;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Authorization and correctness rules for applications.
 *
 * <p>The headline fix is that a job id used to be accepted verbatim: applying
 * to a DRAFT or CLOSED posting succeeded silently. The state machine is new
 * too — previously any status could be set to any other.</p>
 */
@ExtendWith(MockitoExtension.class)
class ApplicationServiceSecurityTest {

    private static final String CANDIDATE = "applicant@test.com";

    /** Matches the id the {@code job(...)} helper assigns. */
    private static final Long JOB_ID = 7L;

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private JobRepository jobRepository;

    @Mock
    private CandidateProfileRepository candidateProfileRepository;

    /**
     * Notifications are out of scope for these tests: what matters here is
     * authorization and state transitions. Mocking it keeps the test about
     * that, and means a test run never depends on a mail transport existing.
     */
    @Mock
    private EmailNotificationService emailNotificationService;

    @Mock
    private MatchingService matchingService;

    @InjectMocks
    private ApplicationService applicationService;

    @BeforeEach
    void stubSave() {
        // Persisting is a no-op in these tests: return the entity unchanged
        // so the mapper has something to read. Lenient because the rejection
        // tests deliberately never reach the save call.
        lenient().when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /* --------------------------- apply gating ----------------------------- */

    @Test
    @DisplayName("applying to a DRAFT job returns 404 so its existence is not confirmed")
    void cannotApplyToDraft() {
        when(jobRepository.findById(7L)).thenReturn(Optional.of(job(JobStatus.DRAFT)));

        assertThatThrownBy(() -> applicationService.applyApplication(7L, CANDIDATE))
                .isInstanceOf(NotFoundException.class);

        verify(applicationRepository, never()).save(any());
    }

    @Test
    @DisplayName("applying to a CLOSED job returns 409 — it was public, so this leaks nothing")
    void cannotApplyToClosed() {
        when(jobRepository.findById(7L)).thenReturn(Optional.of(job(JobStatus.CLOSED)));

        assertThatThrownBy(() -> applicationService.applyApplication(7L, CANDIDATE))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("no longer accepting");

        verify(applicationRepository, never()).save(any());
    }

    @Test
    @DisplayName("applying to a job that does not exist returns 404")
    void cannotApplyToMissingJob() {
        when(jobRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> applicationService.applyApplication(99L, CANDIDATE))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("a duplicate application is a 409, checked before anything is written")
    void duplicateApplicationRejected() {
        when(jobRepository.findById(7L)).thenReturn(Optional.of(job(JobStatus.PUBLISHED)));
        when(candidateProfileRepository.findByUserEmail(CANDIDATE))
                .thenReturn(Optional.of(candidate(3L)));
        when(applicationRepository.existsByJobIdAndCandidateId(7L, 3L)).thenReturn(true);

        assertThatThrownBy(() -> applicationService.applyApplication(7L, CANDIDATE))
                .isInstanceOf(ConflictException.class);

        verify(applicationRepository, never()).save(any());
    }

    @Test
    @DisplayName("a published job accepts a new application with status APPLIED")
    void publishedJobAcceptsApplication() {
        when(jobRepository.findById(7L)).thenReturn(Optional.of(job(JobStatus.PUBLISHED)));
        when(candidateProfileRepository.findByUserEmail(CANDIDATE))
                .thenReturn(Optional.of(candidate(3L)));
        when(applicationRepository.existsByJobIdAndCandidateId(7L, 3L)).thenReturn(false);
        when(matchingService.match(any(), any())).thenReturn(matchResult(80));

        ApplicationResponse response = applicationService.applyApplication(7L, CANDIDATE);

        assertThat(response.getStatus()).isEqualTo("APPLIED");
        assertThat(response.getJobId()).isEqualTo(7L);
        assertThat(response.getMatchScore()).isEqualTo(80);
    }

    /* --------------------------- state machine ---------------------------- */

    @Test
    @DisplayName("APPLIED -> SHORTLISTED is allowed")
    void appliedToShortlistedAllowed() {
        stubExistingApplication(ApplicationStatus.APPLIED);

        ApplicationResponse response = applicationService.updateApplicationStatus(1L, ApplicationStatus.SHORTLISTED);

        assertThat(response.getStatus()).isEqualTo("SHORTLISTED");
    }

    @Test
    @DisplayName("APPLIED -> OFFERED is rejected; the pipeline cannot be skipped")
    void appliedToOfferedRejected() {
        stubExistingApplication(ApplicationStatus.APPLIED);

        assertThatThrownBy(() -> applicationService.updateApplicationStatus(1L, ApplicationStatus.OFFERED))
                .isInstanceOf(InvalidTransitionException.class)
                .hasMessageContaining("APPLIED")
                .hasMessageContaining("OFFERED");
    }

    @Test
    @DisplayName("a REJECTED application cannot be rewound to APPLIED")
    void rejectedCannotBeReopened() {
        stubExistingApplication(ApplicationStatus.REJECTED);

        assertThatThrownBy(() -> applicationService.updateApplicationStatus(1L, ApplicationStatus.APPLIED))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    @DisplayName("re-setting the current status is a no-op, not an error")
    void sameStatusIsIdempotent() {
        stubExistingApplication(ApplicationStatus.SHORTLISTED);

        ApplicationResponse response = applicationService.updateApplicationStatus(1L, ApplicationStatus.SHORTLISTED);

        assertThat(response.getStatus()).isEqualTo("SHORTLISTED");
    }

    @Test
    @DisplayName("a null status is a 400 rather than a 500")
    void nullStatusRejected() {
        assertThatThrownBy(() -> applicationService.updateApplicationStatus(1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("status is required");
    }

    /* ------------------------------ sorting -------------------------------- */

    @Test
    @DisplayName("the candidate list asks the database for best-match-first ordering")
    void orderingIsPushedToTheDatabase() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        when(applicationRepository.findPageByCandidateUserEmail(eq(CANDIDATE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(application(1L, 80))));

        applicationService.getMyApplications(CANDIDATE, PageRequest.of(0, 10));

        verify(applicationRepository).findPageByCandidateUserEmail(eq(CANDIDATE), captor.capture());

        // The page request the caller asked for must survive...
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(10);

        // ...and carry the ordering, because a paged list sorted in memory
        // would be sorted only within its own page.
        assertThat(captor.getValue().getSort().stream()
                .map(order -> order.getProperty() + " " + order.getDirection()))
                .containsExactly("matchScore DESC", "appliedAt DESC");
    }

    @Test
    @DisplayName("an unscored application still sorts last rather than crashing the sort")
    void nullMatchScoreIsHandledByTheSortDefinition() {
        // The old implementation compared scores in Java, so a null unboxed
        // and threw a 500; the null-safety now lives in the ORDER BY, where
        // MySQL places NULLs last under DESC. What this test pins is that the
        // column being ordered is the nullable one and the mapping tolerates
        // it - the ordering itself is exercised by the container-backed test.
        Application unscored = application(2L, null);
        when(applicationRepository.findPageByCandidateUserEmail(eq(CANDIDATE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(unscored)));

        Page<ApplicationResponse> results = applicationService.getMyApplications(
                CANDIDATE, PageRequest.of(0, 10));

        assertThat(results.getContent())
                .extracting(ApplicationResponse::getMatchScore)
                .containsExactly((Integer) null);
    }

    /* ------------------------------ filtering ------------------------------ */

    @Test
    @DisplayName("a recruiter's status filter reaches the database instead of being applied client-side")
    void statusFilterIsDelegated() {
        ArgumentCaptor<ApplicationStatus> status = ArgumentCaptor.forClass(ApplicationStatus.class);
        when(applicationRepository.findPageByJobId(eq(JOB_ID), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(application(1L, 70))));

        applicationService.getApplicationsForJob(JOB_ID, ApplicationStatus.SHORTLISTED,
                PageRequest.of(0, 20));

        verify(applicationRepository).findPageByJobId(eq(JOB_ID), status.capture(), any(Pageable.class));
        assertThat(status.getValue()).isEqualTo(ApplicationStatus.SHORTLISTED);
    }

    /* ------------------------------- helpers ------------------------------- */

    private void stubExistingApplication(ApplicationStatus current) {
        Application application = application(1L, 50);
        application.setStatus(current);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
    }

    private Job job(JobStatus status) {
        Job job = new Job();
        job.setId(7L);
        job.setTitle("Backend Engineer");
        job.setRequiredSkills("java");
        job.setStatus(status);
        return job;
    }

    private CandidateProfile candidate(long id) {
        CandidateProfile candidate = new CandidateProfile();
        candidate.setId(id);
        candidate.setSkills("java");
        return candidate;
    }

    private Application application(long id, Integer matchScore) {
        Application application = new Application();
        application.setId(id);
        application.setJob(job(JobStatus.PUBLISHED));
        application.setCandidate(candidate(3L));
        application.setStatus(ApplicationStatus.APPLIED);
        application.setMatchScore(matchScore);
        return application;
    }

    /** A stubbed match — the engine itself is covered by {@code MatchingServiceTest}. */
    private MatchResult matchResult(int score) {
        MatchResult result = new MatchResult();
        result.setScore(score);
        return result;
    }
}
