package com.example.smarthire.repository;

import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface JobRepository extends JpaRepository<Job, Long> {

    @Query("SELECT j FROM Job j WHERE j.status = :status " +
           "AND LOWER(COALESCE(j.requiredSkills, '')) LIKE :skill " +
           "AND LOWER(COALESCE(j.location, '')) LIKE :location")
    Page<Job> search(@Param("status") JobStatus status,
                     @Param("skill") String skill,
                     @Param("location") String location,
                     Pageable pageable);

    /**
     * A recruiter's own postings, bounded and ordered by the caller so the
     * response size is capped and the ordering is deterministic.
     */
    List<Job> findByRecruiterId(Long recruiterId, Pageable pageable);

    /** Used by the public listing so DRAFT/CLOSED postings are never exposed. */
    Page<Job> findByStatus(JobStatus status, Pageable pageable);
}
