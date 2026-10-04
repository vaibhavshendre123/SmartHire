package com.example.smarthire.service;

import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.JobRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Authorization rules for jobs.
 *
 * <p>Covers the two bugs this phase fixes: unpublished postings readable by
 * anyone who knew the id, and an ownership check that silently granted access
 * whenever the owning relationship was missing.</p>
 */
@ExtendWith(MockitoExtension.class)
class JobServiceSecurityTest {

    private static final String OWNER = "owner@acme.test";
    private static final String OTHER = "other@acme.test";

    @Mock
    private JobRepository jobRepository;

    @Mock
    private RecruiterProfileRepository recruiterProfileRepository;

    @InjectMocks
    private JobService jobService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /* --------------------------- job visibility --------------------------- */

    @Test
    @DisplayName("anonymous callers see PUBLISHED jobs")
    void publishedJobVisibleToAnonymous() {
        when(jobRepository.findById(1L)).thenReturn(java.util.Optional.of(job(JobStatus.PUBLISHED, OWNER)));

        JobResponse response = jobService.getJobById(1L);

        assertThat(response.getStatus()).isEqualTo(JobStatus.PUBLISHED);
    }

    @Test
    @DisplayName("anonymous callers get 404 for a DRAFT — not 403, which would confirm it exists")
    void anonymousCannotSeeDraft() {
        when(jobRepository.findById(1L)).thenReturn(java.util.Optional.of(job(JobStatus.DRAFT, OWNER)));

        assertThatThrownBy(() -> jobService.getJobById(1L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("another recruiter gets 404 for someone else's DRAFT")
    void otherRecruiterCannotSeeDraft() {
        authenticate(OTHER, "RECRUITER");
        when(jobRepository.findById(1L)).thenReturn(java.util.Optional.of(job(JobStatus.DRAFT, OWNER)));

        assertThatThrownBy(() -> jobService.getJobById(1L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("the owning recruiter can read their own DRAFT")
    void ownerCanSeeOwnDraft() {
        authenticate(OWNER, "RECRUITER");
        when(jobRepository.findById(1L)).thenReturn(java.util.Optional.of(job(JobStatus.DRAFT, OWNER)));

        JobResponse response = jobService.getJobById(1L);

        assertThat(response.getStatus()).isEqualTo(JobStatus.DRAFT);
    }

    @Test
    @DisplayName("an admin can read any DRAFT")
    void adminCanSeeDraft() {
        authenticate("root@acme.test", "ADMIN");
        when(jobRepository.findById(1L)).thenReturn(java.util.Optional.of(job(JobStatus.DRAFT, OWNER)));

        assertThat(jobService.getJobById(1L).getStatus()).isEqualTo(JobStatus.DRAFT);
    }

    @Test
    @DisplayName("a candidate cannot read a DRAFT they do not own")
    void candidateCannotSeeDraft() {
        authenticate("applicant@test.com", "CANDIDATE");
        when(jobRepository.findById(1L)).thenReturn(java.util.Optional.of(job(JobStatus.DRAFT, OWNER)));

        assertThatThrownBy(() -> jobService.getJobById(1L))
                .isInstanceOf(NotFoundException.class);
    }

    /* ------------------------ fail-closed ownership ----------------------- */

    @Test
    @DisplayName("a job with no recruiter is NOT treated as owned by everyone")
    void missingRecruiterFailsClosed() {
        Job job = job(JobStatus.PUBLISHED, null);

        assertThatThrownBy(() -> jobService.assertJobOwnership(job, OTHER, false))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("a recruiter profile with no linked user fails closed")
    void missingUserFailsClosed() {
        Job job = job(JobStatus.PUBLISHED, OWNER);
        job.getRecruiter().setUser(null);

        assertThatThrownBy(() -> jobService.assertJobOwnership(job, OTHER, false))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("the owning recruiter passes the ownership check")
    void ownerPassesOwnershipCheck() {
        jobService.assertJobOwnership(job(JobStatus.PUBLISHED, OWNER), OWNER, false);
        // no exception
    }

    @Test
    @DisplayName("ownership is matched case-insensitively")
    void ownershipIsCaseInsensitive() {
        jobService.assertJobOwnership(job(JobStatus.PUBLISHED, "Owner@Acme.Test"), "owner@acme.test", false);
    }

    @Test
    @DisplayName("a different recruiter is rejected")
    void differentRecruiterRejected() {
        assertThatThrownBy(() -> jobService.assertJobOwnership(job(JobStatus.PUBLISHED, OWNER), OTHER, false))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("an admin bypasses ownership even for an orphaned job")
    void adminBypassesOwnership() {
        jobService.assertJobOwnership(job(JobStatus.PUBLISHED, null), OTHER, true);
    }

    /* ------------------------------- search -------------------------------- */

    @Test
    @DisplayName("SQL LIKE wildcards in the skill filter are escaped")
    void likeWildcardsAreEscaped() {
        when(jobRepository.search(any(), anyString(), anyString(), any())).thenReturn(Page.empty());

        jobService.searchJobs("100%", "a_b", PageRequest.of(0, 10));

        ArgumentCaptor<String> skill = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> location = ArgumentCaptor.forClass(String.class);
        verify(jobRepository).search(eq(JobStatus.PUBLISHED), skill.capture(), location.capture(), any());

        assertThat(skill.getValue()).isEqualTo("%100\\%%");
        assertThat(location.getValue()).isEqualTo("%a\\_b%");
    }

    @Test
    @DisplayName("an escaped backslash in the query cannot smuggle a wildcard")
    void backslashIsEscapedFirst() {
        when(jobRepository.search(any(), anyString(), anyString(), any())).thenReturn(Page.empty());

        jobService.searchJobs("a\\%", null, PageRequest.of(0, 10));

        ArgumentCaptor<String> skill = ArgumentCaptor.forClass(String.class);
        verify(jobRepository).search(eq(JobStatus.PUBLISHED), skill.capture(), anyString(), any());

        // "a\%" -> each backslash doubled, then % escaped -> a\\%
        assertThat(skill.getValue()).isEqualTo("%a\\\\\\%%");
    }

    @Test
    @DisplayName("a blank search term still matches everything")
    void blankSearchMatchesEverything() {
        when(jobRepository.search(any(), anyString(), anyString(), any())).thenReturn(Page.empty());

        jobService.searchJobs(null, "  ", PageRequest.of(0, 10));

        ArgumentCaptor<String> skill = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> location = ArgumentCaptor.forClass(String.class);
        verify(jobRepository).search(eq(JobStatus.PUBLISHED), skill.capture(), location.capture(), any());

        assertThat(skill.getValue()).isEqualTo("%");
        assertThat(location.getValue()).isEqualTo("%");
    }

    /* ------------------------------- helpers ------------------------------- */

    private Job job(JobStatus status, String ownerEmail) {
        Job job = new Job();
        job.setId(7L);
        job.setTitle("Backend Engineer");
        job.setRequiredSkills("java,spring");
        job.setLocation("Remote");
        job.setStatus(status);

        if (ownerEmail != null) {
            User user = new User();
            user.setEmail(ownerEmail);
            RecruiterProfile recruiter = new RecruiterProfile();
            recruiter.setUser(user);
            recruiter.setCompanyName("Acme");
            job.setRecruiter(recruiter);
        }
        return job;
    }

    private void authenticate(String email, String authority) {
        UserDetails principal = new org.springframework.security.core.userdetails.User(
                email, "n/a", AuthorityUtils.createAuthorityList(authority));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
