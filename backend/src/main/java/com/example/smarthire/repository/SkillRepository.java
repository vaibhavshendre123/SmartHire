package com.example.smarthire.repository;

import com.example.smarthire.entity.Skill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SkillRepository extends JpaRepository<Skill, Long> {

    /** The one row with this canonical key, or none. */
    Optional<Skill> findByNormalised(String normalised);

    /**
     * Bulk lookup for a normalisation pass — one query for a whole skill list
     * rather than one per skill.
     *
     * <p>Callers must expect fewer rows back than keys in: any key with no row
     * yet is a skill nobody has used before and has to be created.</p>
     */
    List<Skill> findByNormalisedIn(Collection<String> normalised);
}
