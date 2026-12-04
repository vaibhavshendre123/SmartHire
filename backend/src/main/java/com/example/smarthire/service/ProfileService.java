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
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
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

    @Autowired
    private SkillService skillService;

    @Autowired
    private ResumeStorageService resumeStorageService;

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

        // Normalise before save so the join rows commit with the profile in
        // one transaction — a separate "sync" step could fail afterwards and
        // leave the string and the tables disagreeing.
        skillService.syncCandidateSkills(profile);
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
        skillService.syncCandidateSkills(profile);
        return toCandidateResponse(candidateProfileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public Optional<CandidateProfileResponse> getCandidateProfile(String email) {
        return candidateProfileRepository.findByUserEmail(email)
                .map(this::toCandidateResponse);
    }

    /* ------------------------------------------------------------------ */
    /*  Resume file                                                        */
    /* ------------------------------------------------------------------ */

    /**
     * Stores an uploaded resume and records it against the caller's profile.
     *
     * <p>Creates the profile if the candidate has not filled one in yet:
     * uploading a CV is the first thing a new user does, and making them save
     * an empty profile first would be a pointless round trip.</p>
     *
     * <h2>Order of operations, and why</h2>
     *
     * <ol>
     *   <li>Validate and write the <b>new</b> file. If validation fails here
     *       nothing has been touched — the old resume still works.</li>
     *   <li>Point the row at it and commit.</li>
     *   <li>Only <b>after</b> the commit, delete the replaced file, via a
     *       transaction synchronization so the ordering survives the fact that
     *       Spring commits when this method returns rather than when it
     *       ends.</li>
     * </ol>
     *
     * <p>Reversing steps 2 and 3 is the version that looks equivalent and is
     * not: delete first, and a rollback leaves the profile referencing a file
     * that is already gone — the candidate's resume silently disappears with
     * no error on screen and nothing they can do about it. Deleting after
     * commit can only ever leave an unreferenced file, which is invisible to
     * the user and safe to clean up later.</p>
     */
    @Transactional
    public CandidateProfileResponse saveResume(String email, MultipartFile file) throws IOException {
        CandidateProfile profile = candidateProfileRepository.findByUserEmail(email)
                .orElseGet(() -> {
                    CandidateProfile created = new CandidateProfile();
                    created.setUser(findUser(email));
                    created.setCreatedAt(LocalDateTime.now());
                    return created;
                });

        ResumeStorageService.StoredResume stored = resumeStorageService.store(file);
        String replaced = profile.getResumeStoredName();

        try {
            resumeStorageService.attach(profile, stored);
            CandidateProfileResponse response =
                    toCandidateResponse(candidateProfileRepository.save(profile));
            deleteAfterCommit(replaced, stored.storedName());
            return response;
        } catch (RuntimeException | Error failed) {
            // The row never committed, so the file we just wrote would be an
            // orphan nobody's database can tell us about. Remove it while we
            // still know its name.
            resumeStorageService.delete(stored.storedName());
            throw failed;
        }
    }

    /**
     * Removes the resume. The file is deleted after the row commits, for the
     * same reason as above — the reverse order risks a profile pointing at a
     * file that no longer exists.
     */
    @Transactional
    public CandidateProfileResponse deleteResume(String email) {
        CandidateProfile profile = candidateProfileRepository.findByUserEmail(email)
                .orElseThrow(() -> new NotFoundException("No candidate profile found"));

        String removed = profile.getResumeStoredName();
        resumeStorageService.detach(profile);
        CandidateProfileResponse response =
                toCandidateResponse(candidateProfileRepository.save(profile));
        deleteAfterCommit(removed, null);
        return response;
    }

    /** Everything needed to stream a resume back to its owner. */
    public record ResumeDownload(String fileName, String contentType, long sizeBytes,
                                 java.time.LocalDateTime uploadedAt, Resource body) {}

    /** Reads the caller's resume for download. 404 when there is none. */
    @Transactional(readOnly = true)
    public ResumeDownload getCandidateResume(String email) throws IOException {
        CandidateProfile profile = candidateProfileRepository.findByUserEmail(email)
                .orElseThrow(() -> new NotFoundException("No candidate profile found"));
        if (!resumeStorageService.isAttached(profile)) {
            throw new NotFoundException("No resume has been uploaded");
        }
        return new ResumeDownload(
                profile.getResumeOriginalName(),
                profile.getResumeContentType() != null
                        ? profile.getResumeContentType() : "application/octet-stream",
                profile.getResumeSizeBytes() != null ? profile.getResumeSizeBytes() : 0L,
                profile.getResumeUploadedAt(),
                resumeStorageService.load(profile.getResumeStoredName()));
    }

    /**
     * Schedules {@code from}'s deletion, unless it is the file being kept.
     *
     * <p>Must run after commit, and must swallow failures: a file we cannot
     * delete is junk in an uploads directory, while failing the request
     * because of it would turn housekeeping into an outage.</p>
     */
    private void deleteAfterCommit(String from, String keep) {
        if (from == null || from.isBlank() || from.equals(keep)) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            resumeStorageService.delete(from);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        resumeStorageService.delete(from);
                    }
                });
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
        // Resume metadata, so the UI can show "resume.pdf, 240 KB" and offer a
        // download without a second request. The stored name is deliberately
        // NOT exposed: it is a server-side path component and callers have no
        // use for it — they go through the download endpoint instead.
        response.setResumeFileName(saved.getResumeOriginalName());
        response.setResumeSizeBytes(saved.getResumeSizeBytes());
        response.setResumeUploadedAt(saved.getResumeUploadedAt());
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
