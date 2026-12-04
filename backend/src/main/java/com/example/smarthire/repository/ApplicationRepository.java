package com.example.smarthire.repository;

import com.example.smarthire.entity.Application;
import com.example.smarthire.enums.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    boolean existsByJobIdAndCandidateId(Long jobId, Long candidateId);

    /**
     * The signed-in candidate's own applications, newest first and bounded.
     *
     * <p>The bound keeps a candidate with thousands of applications from
     * receiving (and the server from building) an unbounded array; the sort
     * makes repeated calls return rows in the same order.</p>
     */
    List<Application> findByCandidateUserEmail(String email, Pageable pageable);

    /**
     * Paged variant used by the paginated candidate list. Deliberately a
     * different method name from {@link #findByCandidateUserEmail} above
     * rather than a different return type: Spring Data resolves derived
     * queries from the method shape, and two methods differing only in
     * {@code List} vs {@code Page} is a common source of ambiguous-query
     * errors. The list variant above still serves the short dashboard slice,
     * which genuinely wants a fixed number of rows, not a page.
     */
    Page<Application> findPageByCandidateUserEmail(String email, Pageable pageable);

    /**
     * Paged applicants for one job, optionally filtered by status.
     *
     * <p>The {@code :status IS NULL OR} guard is what makes the filter
     * optional in a single query. Spring Data's derived-query form
     * ({@code findByJobId(Long, ApplicationStatus, Pageable)}) would emit
     * {@code status = null} for a null argument, which in SQL matches nothing
     * — so "no filter" would quietly return an empty page.</p>
     */
    @Query("SELECT a FROM Application a WHERE a.job.id = :jobId "
            + "AND (:status IS NULL OR a.status = :status)")
    Page<Application> findPageByJobId(@Param("jobId") Long jobId,
                                      @Param("status") ApplicationStatus status,
                                      Pageable pageable);

    /**
     * Applications across every job the recruiter owns, in one page.
     *
     * <p>This exists because the alternative — the client loading the
     * recruiter's jobs and then firing one request per job — cannot be
     * paginated at all. That fan-out is O(jobs) round trips, and the only
     * ordering it can produce is "all of job 1's applicants, then all of job
     * 2's", so there is no such thing as page 2 of the list. Grouping by job
     * is now a presentation concern done over one page of real data.</p>
     *
     * <p>{@code :jobId} and {@code :status} are both optional using the same
     * null-guard pattern as above.</p>
     */
    @Query("SELECT a FROM Application a WHERE a.job.recruiter.user.email = :email "
            + "AND (:jobId IS NULL OR a.job.id = :jobId) "
            + "AND (:status IS NULL OR a.status = :status)")
    Page<Application> findPageForRecruiter(@Param("email") String email,
                                           @Param("jobId") Long jobId,
                                           @Param("status") ApplicationStatus status,
                                           Pageable pageable);

    /**
     * Job ids the candidate has already applied to, newest first.
     *
     * <p>Projects just the ids: recommendations exclude applied-to postings,
     * and loading whole entities for that would be wasted work. A candidate's
     * own history is inherently bounded, which is what makes this safe to run
     * on every recommendation request.</p>
     */
    @Query("SELECT a.job.id FROM Application a WHERE a.candidate.user.email = :email ORDER BY a.appliedAt DESC")
    List<Long> findAppliedJobIdsByCandidateEmail(@Param("email") String email);

    /**
     * Application counts per status for one candidate — one grouped query
     * instead of four {@code count} round-trips.
     *
     * @return rows of {@code [ApplicationStatus, Long]}; never {@code null}
     */
    @Query("SELECT a.status, COUNT(a) FROM Application a "
            + "WHERE a.candidate.user.email = :email GROUP BY a.status")
    List<Object[]> countByStatusForCandidate(@Param("email") String email);

    /**
     * Application counts per status across every job the recruiter owns.
     *
     * @return rows of {@code [ApplicationStatus, Long]}
     */
    @Query("SELECT a.status, COUNT(a) FROM Application a "
            + "WHERE a.job.recruiter.user.email = :email GROUP BY a.status")
    List<Object[]> countByStatusForRecruiter(@Param("email") String email);

    /** Newest applications to the recruiter's own jobs, bounded by the caller. */
    @Query("SELECT a FROM Application a WHERE a.job.recruiter.user.email = :email "
            + "ORDER BY a.appliedAt DESC")
    List<Application> findRecentForRecruiter(@Param("email") String email, Pageable pageable);
}
