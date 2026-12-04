package com.example.smarthire.service;

import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.Skill;
import com.example.smarthire.repository.SkillRepository;
import com.example.smarthire.util.SkillNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Writes skill rows and keeps the join tables in step with the legacy
 * comma-separated columns.
 *
 * <h2>The write path</h2>
 *
 * <p>{@code Job.requiredSkills} and {@code CandidateProfile.skills} stay the
 * input format — every existing endpoint, the API contract and the React forms
 * all speak comma-separated text, and changing that contract is a separate,
 * breaking change. What changes is that saving a row now also resolves those
 * fragments against {@code skills} and rewrites the join rows for that one
 * owner.</p>
 *
 * <p>Only the owner's links are rewritten, never anyone else's: skills are
 * shared vocabulary, but the association is not. Replacing the collection for
 * one job cannot disturb another.</p>
 *
 * <h2>Races on the unique key</h2>
 *
 * <p>{@code skills.normalised} is unique, so two requests creating "kubernetes"
 * at the same time both pass the existence check and one loses. The loser is
 * caught here and re-reads the row the winner committed, instead of letting a
 * constraint violation surface as a 500. This is the same shape as the
 * duplicate-application defence in {@code ApplicationService}, and for the
 * same reason: check-then-insert is not atomic, so the check is a
 * fast path and the constraint remains the guarantee.</p>
 */
@Service
public class SkillService {

    private static final Logger log = LoggerFactory.getLogger(SkillService.class);

    private final SkillRepository skillRepository;

    public SkillService(SkillRepository skillRepository) {
        this.skillRepository = skillRepository;
    }

    /**
     * Resolves canonical keys to skill rows, creating any that do not exist.
     *
     * @param canonicalKeys keys that have already been through
     *                      {@link SkillNormalizer#canonical}
     */
    @Transactional
    public Set<Skill> resolveOrCreate(Collection<String> canonicalKeys) {
        if (canonicalKeys == null || canonicalKeys.isEmpty()) {
            return Set.of();
        }
        SkillNormalizer.requireFitsColumn(canonicalKeys);

        Set<Skill> resolved = new LinkedHashSet<>(
                skillRepository.findByNormalisedIn(canonicalKeys));

        Set<String> missing = canonicalKeys.stream()
                .filter(key -> resolved.stream().noneMatch(s -> s.getNormalised().equals(key)))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        for (String key : missing) {
            resolved.add(createIgnoringRace(key));
        }
        return resolved;
    }

    /**
     * Creates a skill row, tolerating a concurrent insert of the same key.
     *
     * @return the new row, or the winner's row when the insert was rejected
     */
    private Skill createIgnoringRace(String key) {
        Skill skill = new Skill();
        skill.setNormalised(key);
        skill.setName(SkillNormalizer.displayFor(key));
        try {
            return skillRepository.saveAndFlush(skill);
        } catch (DataIntegrityViolationException raced) {
            // Somebody inserted this exact key between our SELECT and INSERT.
            // They won; the vocabulary is identical either way.
            log.debug("Lost race creating skill '{}', reusing the existing row", key);
            return skillRepository.findByNormalised(key)
                    .orElseThrow(() -> raced);
        }
    }

    /**
     * Replaces a job's skill links from its {@code requiredSkills} string.
     *
     * <p>Called from the job write path and from the startup backfill, which
     * is what keeps the two in step: there is no separate "sync" code path to
     * forget.</p>
     */
    @Transactional
    public void syncJobSkills(Job job) {
        job.setSkillSet(resolveOrCreate(SkillNormalizer.split(job.getRequiredSkills())));
    }

    /** Same, for a candidate profile's {@code skills} string. */
    @Transactional
    public void syncCandidateSkills(CandidateProfile profile) {
        profile.setSkillSet(resolveOrCreate(SkillNormalizer.split(profile.getSkills())));
    }

    /**
     * Canonical keys for a job, read from the join table.
     *
     * <p>Matching prefers this over re-splitting the string: the join table is
     * what the unique constraint guarantees is consistent, and it is indexed.
     * Returns an empty list for a job whose links have not been written yet,
     * which lets the matcher fall back to the string rather than scoring
     * everything as a zero.</p>
     */
    public List<String> jobSkillKeys(Job job) {
        return keysOf(job.getSkillSet());
    }

    /** Canonical keys for a candidate profile. */
    public List<String> candidateSkillKeys(CandidateProfile profile) {
        return keysOf(profile.getSkillSet());
    }

    private List<String> keysOf(Set<Skill> skills) {
        if (skills == null || skills.isEmpty()) {
            return List.of();
        }
        return skills.stream().map(Skill::getNormalised).toList();
    }

    /**
     * Looks up rows for a set of display names in one query — used by the
     * admin vocabulary view.
     */
    @Transactional(readOnly = true)
    public Map<String, Skill> findByCanonical(Collection<String> keys) {
        return skillRepository.findByNormalisedIn(keys).stream()
                .collect(Collectors.toMap(Skill::getNormalised, Function.identity(),
                        (a, b) -> a));
    }
}
