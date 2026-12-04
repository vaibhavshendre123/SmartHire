package com.example.smarthire.repository;

import com.example.smarthire.entity.CandidateProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CandidateProfileRepository extends JpaRepository<CandidateProfile, Long> {

    Optional<CandidateProfile> findByUserEmail(String email);

    /**
     * Profiles whose normalised skill links are missing but whose skill string
     * can supply them — the V3 backfill's working set. See the equivalent
     * method on {@link JobRepository} for why this is "missing" rather than
     * "all".
     */
    @Query("SELECT p FROM CandidateProfile p WHERE p.skillSet IS EMPTY "
            + "AND p.skills IS NOT NULL AND p.skills <> ''")
    List<CandidateProfile> findProfilesMissingSkillLinks();
}
