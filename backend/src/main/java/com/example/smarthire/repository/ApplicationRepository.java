package com.example.smarthire.repository;

import com.example.smarthire.entity.Application;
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

    /** Applications for one job — recruiters only, reached via an owned job. */
    List<Application> findByJobId(Long jobId, Pageable pageable);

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
