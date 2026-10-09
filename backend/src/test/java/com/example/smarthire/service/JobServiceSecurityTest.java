package com.example.smarthire.service;

import com.example.smarthire.dto.request.JobQuery;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.JobSort;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.JobRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import com.example.smarthire.util.LikePatterns;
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
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
    @DisplayName("search is executed by the database, not by filtering rows in Java")
    void searchRunsAsASpecificationQuery() {
        when(jobRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        jobService.searchJobs(new JobQuery("java", "spring", "Remote", 3, JobSort.NEWEST),
                PageRequest.of(0, 10));

        verify(jobRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("SQL LIKE wildcards in a filter are escaped before they reach SQL")
    void likeWildcardsAreEscaped() {
        assertThat(LikePatterns.contains("100%")).isEqualTo("%100\\%%");
        assertThat(LikePatterns.contains("a_b")).isEqualTo("%a\\_b%");
    }

    @Test
    @DisplayName("an escaped backslash in the query cannot smuggle a wildcard")
    void backslashIsEscapedFirst() {
        // "a\%" -> backslash doubled first, then % escaped -> a\\\%
        assertThat(LikePatterns.contains("a\\%")).isEqualTo("%a\\\\\\%%");
    }

    @Test
    @DisplayName("a blank search term still matches everything")
    void blankSearchMatchesEverything() {
        assertThat(LikePatterns.contains(null)).isEqualTo("%");
        assertThat(LikePatterns.contains("  ")).isEqualTo("%");
    }

    @Test
    @DisplayName("requested ordering reaches the database as an allow-listed sort")
    void orderingComesFromTheAllowList() {
        when(jobRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        jobService.searchJobs(new JobQuery(null, null, null, null, JobSort.OLDEST),
                PageRequest.of(2, 5));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(jobRepository).findAll(any(Specification.class), pageable.capture());

        Pageable used = pageable.getValue();
        assertThat(used.getPageNumber()).isEqualTo(2);
        assertThat(used.getPageSize()).isEqualTo(5);
        assertThat(used.getSort().getOrderFor("createdAt").isAscending()).isTrue();
    }

    @Test
    @DisplayName("relevance ordering is left to the specification, not repeated in the pageable")
    void relevanceSortLeavesPageableUnsorted() {
        when(jobRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        jobService.searchJobs(new JobQuery("java", null, null, null, JobSort.RELEVANT),
                PageRequest.of(0, 10));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(jobRepository).findAll(any(Specification.class), pageable.capture());

        // A pageable sort would overwrite the criteria ORDER BY and silently
        // turn "relevant" into "newest".
        assertThat(pageable.getValue().getSort().isSorted()).isFalse();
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
