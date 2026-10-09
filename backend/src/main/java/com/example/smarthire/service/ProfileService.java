package com.example.smarthire.service;

import com.example.smarthire.dto.request.CandidateProfileRequest;
import com.example.smarthire.dto.request.RecruiterProfileRequest;
import com.example.smarthire.dto.response.CandidateProfileResponse;
import com.example.smarthire.dto.response.RecruiterProfileResponse;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import com.example.smarthire.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class ProfileService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    @Autowired
    private RecruiterProfileRepository recruiterProfileRepository;

    /* ------------------------------------------------------------------ */
    /*  Candidate profile                                                  */
    /* ------------------------------------------------------------------ */

    /**
     * Creates the caller's candidate profile.
     *
     * <p>Refuses to silently overwrite: if a profile already exists the caller
     * should use the update path. Kept as a separate method so the two HTTP
     * verbs have honest, distinct behaviour.</p>
     */
    @Transactional
    public CandidateProfileResponse createCandidateProfile(CandidateProfileRequest request, String email) {
        User user = findUser(email);

        if (candidateProfileRepository.findByUserEmail(email).isPresent()) {
            throw new com.example.smarthire.exception.ConflictException(
                    "A candidate profile already exists for this account");
        }

        CandidateProfile profile = new CandidateProfile();
        profile.setUser(user);
        applyCandidate(profile, request);
        profile.setCreatedAt(LocalDateTime.now());

        return toCandidateResponse(candidateProfileRepository.save(profile));
    }

    /**
     * Creates the caller's candidate profile if absent, otherwise updates it.
     *
     * <p>This upsert replaces the previous create-only behaviour, which made
     * every second save fail on the {@code UNIQUE(user_id)} index.</p>
     */
    @Transactional
    public CandidateProfileResponse saveCandidateProfile(CandidateProfileRequest request, String email) {
        User user = findUser(email);

        CandidateProfile profile = candidateProfileRepository.findByUserEmail(email)
                .orElseGet(() -> {
                    CandidateProfile created = new CandidateProfile();
                    created.setUser(user);
                    created.setCreatedAt(LocalDateTime.now());
                    return created;
                });

        applyCandidate(profile, request);
        return toCandidateResponse(candidateProfileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public Optional<CandidateProfileResponse> getCandidateProfile(String email) {
        return candidateProfileRepository.findByUserEmail(email)
                .map(this::toCandidateResponse);
    }

    /* ------------------------------------------------------------------ */
    /*  Recruiter profile                                                  */
    /* ------------------------------------------------------------------ */

    @Transactional
    public RecruiterProfileResponse createRecruiterProfile(RecruiterProfileRequest request, String email) {
        User user = findUser(email);

        if (recruiterProfileRepository.findByUserEmail(email).isPresent()) {
            throw new com.example.smarthire.exception.ConflictException(
                    "A company profile already exists for this account");
        }

        RecruiterProfile profile = new RecruiterProfile();
        profile.setUser(user);
        applyRecruiter(profile, request);
        profile.setCreatedAt(LocalDateTime.now());

        return toRecruiterResponse(recruiterProfileRepository.save(profile));
    }

    @Transactional
    public RecruiterProfileResponse saveRecruiterProfile(RecruiterProfileRequest request, String email) {
        User user = findUser(email);

        RecruiterProfile profile = recruiterProfileRepository.findByUserEmail(email)
                .orElseGet(() -> {
                    RecruiterProfile created = new RecruiterProfile();
                    created.setUser(user);
                    created.setCreatedAt(LocalDateTime.now());
                    return created;
                });

        applyRecruiter(profile, request);
        return toRecruiterResponse(recruiterProfileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public Optional<RecruiterProfileResponse> getRecruiterProfile(String email) {
        return recruiterProfileRepository.findByUserEmail(email)
                .map(this::toRecruiterResponse);
    }

    /**
     * Resolves the recruiter profile id for the given account — required by the
     * job endpoints, which previously could only learn it from a create response.
     */
    @Transactional(readOnly = true)
    public Optional<Long> findRecruiterProfileId(String email) {
        return recruiterProfileRepository.findByUserEmail(email).map(RecruiterProfile::getId);
    }

    /* ------------------------------------------------------------------ */
    /*  Internals                                                          */
    /* ------------------------------------------------------------------ */

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + email));
    }

    private void applyCandidate(CandidateProfile profile, CandidateProfileRequest request) {
        profile.setFullName(request.getFullName());
        profile.setSkills(request.getSkills());
        profile.setExperienceYears(request.getExperienceYears());
        profile.setResumeLink(request.getResumeLink());
        profile.setLocation(trimToNull(request.getLocation()));
        profile.setPreferredWorkMode(request.getPreferredWorkMode());
        profile.setExpectedSalaryMin(request.getExpectedSalaryMin());
        profile.setExpectedSalaryMax(request.getExpectedSalaryMax());
    }

    private void applyRecruiter(RecruiterProfile profile, RecruiterProfileRequest request) {
        profile.setCompanyName(request.getCompanyName());
        profile.setDesignation(request.getDesignation());
    }

    private CandidateProfileResponse toCandidateResponse(CandidateProfile saved) {
        CandidateProfileResponse response = new CandidateProfileResponse();
        response.setId(saved.getId());
        response.setFullName(saved.getFullName());
        response.setSkills(saved.getSkills());
        response.setExperienceYears(saved.getExperienceYears());
        response.setResumeLink(saved.getResumeLink());
        response.setLocation(saved.getLocation());
        response.setPreferredWorkMode(saved.getPreferredWorkMode());
        response.setExpectedSalaryMin(saved.getExpectedSalaryMin());
        response.setExpectedSalaryMax(saved.getExpectedSalaryMax());
        return response;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private RecruiterProfileResponse toRecruiterResponse(RecruiterProfile saved) {
        RecruiterProfileResponse response = new RecruiterProfileResponse();
        response.setId(saved.getId());
        response.setCompanyName(saved.getCompanyName());
        response.setDesignation(saved.getDesignation());
        return response;
    }
}
