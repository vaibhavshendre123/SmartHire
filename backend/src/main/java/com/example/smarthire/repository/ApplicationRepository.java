package com.example.smarthire.repository;

import com.example.smarthire.entity.Application;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
