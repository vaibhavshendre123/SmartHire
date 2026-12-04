package com.example.smarthire.repository;

import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    /**
     * A recruiter's own postings, bounded and ordered by the caller so the
     * response size is capped and the ordering is deterministic.
     *
     * <p>{@code recruiter} is fetched in the same query: the DTO mapper reads
     * {@code companyName}, and without the graph every row would trigger a
     * second SELECT — the classic N+1 on a listing page.</p>
     */
    @EntityGraph(attributePaths = "recruiter")
    List<Job> findByRecruiterId(Long recruiterId, Pageable pageable);

    /**
     * Used by the public listing so DRAFT/CLOSED postings are never exposed.
     * Recruiter fetched eagerly for the same N+1 reason as above.
     */
    @EntityGraph(attributePaths = "recruiter")
    Page<Job> findByStatus(JobStatus status, Pageable pageable);

    /**
     * Job counts per status for one recruiter — the aggregate behind the
     * dashboard, one grouped query instead of one per tile.
     *
     * @return rows of {@code [JobStatus, Long]}
     */
    @Query("SELECT j.status, COUNT(j) FROM Job j "
            + "WHERE j.recruiter.user.email = :email GROUP BY j.status")
    List<Object[]> countByStatusForRecruiter(@Param("email") String email);

    /**
     * Jobs whose normalised skill links have not been written yet, but which
     * do have a skill string to derive them from.
     *
     * <p>This is the working set for the V3 backfill. It asks for "missing
     * links" rather than "all jobs" so that after the first successful run the
     * result is empty: subsequent boots cost one probe instead of
     * re-normalising every posting every time the application starts.</p>
     *
     * <p>{@code IS EMPTY} rather than {@code IS NULL}. A many-to-many
     * collection is never null — it is an empty set when no rows exist — so
     * the {@code IS NULL} form matches nothing and the backfill would quietly
     * do no work forever.</p>
     */
    @Query("SELECT j FROM Job j WHERE j.skillSet IS EMPTY "
            + "AND j.requiredSkills IS NOT NULL AND j.requiredSkills <> ''")
    List<Job> findJobsMissingSkillLinks();

    /*
     * Specification-based search (searchJobs) inherits
     * JpaSpecificationExecutor#findAll. Those queries cannot carry an
     * @EntityGraph, so Job.recruiter is annotated @BatchSize — a page of
     * results costs one extra query for all recruiters on it, never one per
     * row.
     */
}
