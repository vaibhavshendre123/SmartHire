package com.example.smarthire.service;

import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-time, idempotent backfill of the normalised skill tables introduced by
 * migration V3.
 *
 * <h2>Why this is code and not a migration</h2>
 *
 * <p>Populating {@code job_skills} and {@code candidate_skills} means
 * splitting every existing comma string into rows. Writing that as SQL
 * requires a recursive CTE in MySQL, which is exactly the kind of dense,
 * clever statement that cannot be exercised without a real database and is
 * miserable to debug when it half-applies. As code it is unit-testable,
 * re-runnable, and it fails loudly rather than partially.</p>
 *
 * <h2>Why it is safe to run on every boot</h2>
 *
 * <p>It only selects rows where the links are <b>missing</b> and a skill
 * string actually exists, so the first boot does the work and every boot
 * after that selects nothing. That makes it correct after a fresh migration,
 * after a restore, and after a partial failure — no flag to flip, no manual
 * step to forget, and no risk of double-inserting links (the primary key
 * would reject that anyway).</p>
 *
 * <p>Failures are logged and rethrown. Swallowing them would leave the
 * database half-normalised with a green startup, which is worse than not
 * starting: the matcher would silently score everything as zero.</p>
 */
@Component
public class SkillBackfill implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SkillBackfill.class);

    private final JobRepository jobRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SkillService skillService;

    public SkillBackfill(JobRepository jobRepository,
                         CandidateProfileRepository candidateProfileRepository,
                         SkillService skillService) {
        this.jobRepository = jobRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.skillService = skillService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int jobs = 0;
        for (var job : jobRepository.findJobsMissingSkillLinks()) {
            skillService.syncJobSkills(job);
            jobs++;
        }

        int profiles = 0;
        for (var profile : candidateProfileRepository.findProfilesMissingSkillLinks()) {
            skillService.syncCandidateSkills(profile);
            profiles++;
        }

        if (jobs > 0 || profiles > 0) {
            log.info("Normalised skills backfilled: {} job(s), {} candidate profile(s)", jobs, profiles);
        } else {
            log.debug("Skill backfill: nothing to do");
        }
    }
}
