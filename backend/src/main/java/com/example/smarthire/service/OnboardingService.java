package com.example.smarthire.service;

import com.example.smarthire.dto.request.EducationRequest;
import com.example.smarthire.dto.request.ExperienceRequest;
import com.example.smarthire.dto.response.EducationResponse;
import com.example.smarthire.dto.response.ExperienceResponse;
import com.example.smarthire.dto.response.OnboardingStatusResponse;
import com.example.smarthire.entity.CandidateEducation;
import com.example.smarthire.entity.CandidateExperience;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.Role;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Onboarding state and the wizard's two list endpoints.
 *
 * <h2>Who this is for</h2>
 *
 * <p>Candidates only, in this phase. A recruiter has no wizard yet — the
 * company setup is a separate flow (see the roadmap) — so their status comes
 * back {@code required=false} and the frontend must not redirect them. That
 * check lives here, not in the client, so adding the recruiter wizard later
 * is a change to this class rather than to every route guard.</p>
 *
 * <h2>Why "replace the whole list" rather than create/update/delete</h2>
 *
 * <p>The wizard always submits what the candidate can see. Per-item endpoints
 * would require the client to work out the diff — which items were deleted,
 * which renamed — and a client that gets that wrong silently drops entries
 * the user thought they had saved. Sending the full list makes the server the
 * one that computes the difference, which is the side that can afford to.</p>
 *
 * <p>The cost is that two tabs editing the same profile can clobber each
 * other. Accepted: this is one person's own history, entered once at
 * onboarding, not a shared document. A version column would be the answer if
 * that ever stopped being true.</p>
 */
@Service
public class OnboardingService {

    /** Enough for anyone; beyond this the input is a script, not a person. */
    private static final int MAX_EDUCATION_ENTRIES = 10;
    private static final int MAX_EXPERIENCE_ENTRIES = 20;

    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateProfileRepository;

    public OnboardingService(UserRepository userRepository,
                             CandidateProfileRepository candidateProfileRepository) {
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
    }

    /**
     * The wizard's single source of truth.
     *
     * <p>Returns a bare, non-pending response for anyone who is not a
     * candidate, so an unhandled recruiter never meets a redirect loop.</p>
     */
    @Transactional(readOnly = true)
    public OnboardingStatusResponse status(String email) {
        User user = findUser(email);

        OnboardingStatusResponse response = new OnboardingStatusResponse();
        response.setRole(user.getRole().name());

        if (user.getRole() != Role.CANDIDATE) {
            response.setRequired(false);
            // A recruiter is by definition finished with a wizard they do not
            // have, so the guard must see this as settled rather than pending.
            response.setCompleted(true);
            return response;
        }

        response.setRequired(true);
        CandidateProfile profile = candidateProfileRepository.findByUserEmail(email).orElse(null);
        if (profile == null) {
            // Never asked. Everything false, both timestamps null, empty lists.
            return response;
        }

        response.setCompleted(profile.getOnboardingCompletedAt() != null);
        response.setSkipped(profile.getOnboardingSkippedAt() != null);
        response.setCompletedAt(profile.getOnboardingCompletedAt());
        response.setSkippedAt(profile.getOnboardingSkippedAt());

        response.setPersonal(notBlank(profile.getFullName()));
        response.setSkills(notBlank(profile.getSkills()));
        // Either form of a resume counts: a candidate who linked a hosted CV
        // has done the step, and making them upload a file too would be
        // inventing work for them.
        response.setResume(notBlank(profile.getResumeStoredName())
                || notBlank(profile.getResumeLink()));

        List<CandidateEducation> education = profile.getEducation();
        response.setEducation(!education.isEmpty());
        response.setEducationEntries(education.stream().map(this::toEducation).toList());

        List<CandidateExperience> experiences = profile.getExperiences();
        response.setExperience(!experiences.isEmpty());
        response.setExperienceEntries(experiences.stream().map(this::toExperience).toList());

        return response;
    }

    /**
     * Replaces the candidate's education list.
     *
     * @throws IllegalArgumentException when the list exceeds
     *         {@link #MAX_EDUCATION_ENTRIES} — a 400, since only a scripted
     *         caller can produce it.
     */
    @Transactional
    public List<EducationResponse> saveEducation(String email, List<EducationRequest> entries) {
        if (entries.size() > MAX_EDUCATION_ENTRIES) {
            throw new IllegalArgumentException(
                    "At most " + MAX_EDUCATION_ENTRIES + " education entries are allowed");
        }
        CandidateProfile profile = findOrCreateProfile(email);

        profile.getEducation().clear();
        for (EducationRequest request : entries) {
            CandidateEducation entry = new CandidateEducation();
            entry.setCandidate(profile);
            entry.setDegree(request.getDegree().trim());
            entry.setInstitution(request.getInstitution().trim());
            entry.setFieldOfStudy(trimToNull(request.getFieldOfStudy()));
            entry.setStartYear(request.getStartYear());
            entry.setEndYear(request.getEndYear());
            entry.setGrade(trimToNull(request.getGrade()));
            profile.getEducation().add(entry);
        }

        candidateProfileRepository.save(profile);
        return profile.getEducation().stream().map(this::toEducation).toList();
    }

    /** Replaces the candidate's work history. Same rationale as above. */
    @Transactional
    public List<ExperienceResponse> saveExperience(String email, List<ExperienceRequest> entries) {
        if (entries.size() > MAX_EXPERIENCE_ENTRIES) {
            throw new IllegalArgumentException(
                    "At most " + MAX_EXPERIENCE_ENTRIES + " experience entries are allowed");
        }
        CandidateProfile profile = findOrCreateProfile(email);

        profile.getExperiences().clear();
        for (ExperienceRequest request : entries) {
            CandidateExperience entry = new CandidateExperience();
            entry.setCandidate(profile);
            entry.setTitle(request.getTitle().trim());
            entry.setCompany(request.getCompany().trim());
            entry.setType(request.getType());
            entry.setStartDate(request.getStartDate());
            // A current role has no end date by definition; if both arrived,
            // validation rejected it, so this branch only ever sees the
            // consistent combination.
            entry.setEndDate(request.isCurrent() ? null : request.getEndDate());
            entry.setCurrent(request.isCurrent());
            entry.setDescription(trimToNull(request.getDescription()));
            profile.getExperiences().add(entry);
        }

        candidateProfileRepository.save(profile);
        return profile.getExperiences().stream().map(this::toExperience).toList();
    }

    /**
     * Marks setup finished.
     *
     * <p>{@code skippedAt} is deliberately left alone when both are present:
     * "originally skipped, later completed" is a real distinction and is far
     * more interesting than either alone. {@link #isPending} treats
     * completion as settled, so preserving it changes nothing about who gets
     * redirected where.</p>
     */
    @Transactional
    public OnboardingStatusResponse complete(String email) {
        CandidateProfile profile = findOrCreateProfile(email);
        profile.setOnboardingCompletedAt(LocalDateTime.now());
        candidateProfileRepository.save(profile);
        return status(email);
    }

    /**
     * Marks setup deliberately declined.
     *
     * <p>Silently idempotent: clicking skip twice, or skipping a profile that
     * is already complete, must not undo a completion. The button is pressed
     * once by a user who wants to get to the dashboard, not by someone
     * managing state.</p>
     */
    @Transactional
    public OnboardingStatusResponse skip(String email) {
        CandidateProfile profile = findOrCreateProfile(email);
        if (profile.getOnboardingCompletedAt() == null && profile.getOnboardingSkippedAt() == null) {
            profile.setOnboardingSkippedAt(LocalDateTime.now());
            candidateProfileRepository.save(profile);
        }
        return status(email);
    }

    /* ------------------------------ internals ----------------------------- */

    /**
     * The profile the wizard writes to, created on first touch.
     *
     * <p>Created rather than 404ing: the wizard's steps are saved in whatever
     * order the candidate completes them, so the first save may well arrive
     * before the personal-details step has been submitted. Requiring the
     * profile to exist would make the ordering of two independent steps
     * load-bearing.</p>
     */
    private CandidateProfile findOrCreateProfile(String email) {
        return candidateProfileRepository.findByUserEmail(email).orElseGet(() -> {
            CandidateProfile created = new CandidateProfile();
            created.setUser(findUser(email));
            created.setCreatedAt(LocalDateTime.now());
            return created;
        });
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + email));
    }

    private EducationResponse toEducation(CandidateEducation entry) {
        EducationResponse response = new EducationResponse();
        response.setId(entry.getId());
        response.setDegree(entry.getDegree());
        response.setInstitution(entry.getInstitution());
        response.setFieldOfStudy(entry.getFieldOfStudy());
        response.setStartYear(entry.getStartYear());
        response.setEndYear(entry.getEndYear());
        response.setGrade(entry.getGrade());
        return response;
    }

    private ExperienceResponse toExperience(CandidateExperience entry) {
        ExperienceResponse response = new ExperienceResponse();
        response.setId(entry.getId());
        response.setTitle(entry.getTitle());
        response.setCompany(entry.getCompany());
        response.setType(entry.getType());
        response.setStartDate(entry.getStartDate());
        response.setEndDate(entry.getEndDate());
        response.setCurrent(entry.isCurrent());
        response.setDescription(entry.getDescription());
        return response;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
