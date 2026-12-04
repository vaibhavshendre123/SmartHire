package com.example.smarthire.controller;

import com.example.smarthire.dto.request.CandidateProfileRequest;
import com.example.smarthire.dto.request.RecruiterProfileRequest;
import com.example.smarthire.dto.response.CandidateProfileResponse;
import com.example.smarthire.dto.response.RecruiterProfileResponse;
import com.example.smarthire.service.ProfileService;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.io.IOException;

@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

    @Autowired
    private ProfileService profileService;

    /* ------------------------------ Candidate ------------------------------ */

    /**
     * GET /api/v1/profile/candidate
     * Returns the caller's own profile, or 404 when none exists yet.
     */
    @GetMapping("/candidate")
    public ResponseEntity<CandidateProfileResponse> getCandidateProfile() {
        return profileService.getCandidateProfile(CurrentUser.email())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/candidate")
    public ResponseEntity<CandidateProfileResponse> createCandidateProfile(
            @Valid @RequestBody CandidateProfileRequest request) {
        return ResponseEntity.ok(
                profileService.createCandidateProfile(request, CurrentUser.email()));
    }

    /** Upsert: creates when absent, updates when present. */
    @PutMapping("/candidate")
    public ResponseEntity<CandidateProfileResponse> updateCandidateProfile(
            @Valid @RequestBody CandidateProfileRequest request) {
        return ResponseEntity.ok(
                profileService.saveCandidateProfile(request, CurrentUser.email()));
    }

    /* ----------------------------- Resume file ---------------------------- */

    /**
     * POST /api/v1/profile/candidate/resume
     *
     * <p>Multipart upload, field name {@code file}. Validation (size, type)
     * lives in {@code ResumeStorageService} so the same rules apply wherever
     * an upload arrives from, and a rejection surfaces as a 400 with a
     * message naming the limit rather than an opaque 500.</p>
     */
    @PostMapping(value = "/candidate/resume", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CandidateProfileResponse> uploadResume(
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(profileService.saveResume(CurrentUser.email(), file));
    }

    /**
     * GET /api/v1/profile/candidate/resume
     *
     * <p>Served as an attachment rather than inline: a resume is a document
     * the candidate downloads and edits, and browsers will happily render a
     * PDF in a tab where it looks like part of the site.</p>
     *
     * <p>The filename in the header is the one the candidate gave it, not the
     * generated name on disk — and it is RFC 5987-encoded so a name with
     * spaces or non-ASCII characters survives the round trip.</p>
     */
    @GetMapping("/candidate/resume")
    public ResponseEntity<Resource> downloadResume() throws IOException {
        ProfileService.ResumeDownload download = profileService.getCandidateResume(CurrentUser.email());

        ContentDisposition attachment = ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment.toString())
                .contentLength(download.sizeBytes())
                .body(download.body());
    }

    /** DELETE /api/v1/profile/candidate/resume */
    @DeleteMapping("/candidate/resume")
    public ResponseEntity<CandidateProfileResponse> deleteResume() {
        return ResponseEntity.ok(profileService.deleteResume(CurrentUser.email()));
    }

    /* ------------------------------ Recruiter ------------------------------ */

    @GetMapping("/recruiter")
    public ResponseEntity<RecruiterProfileResponse> getRecruiterProfile() {
        return profileService.getRecruiterProfile(CurrentUser.email())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/recruiter")
    public ResponseEntity<RecruiterProfileResponse> createRecruiterProfile(
            @Valid @RequestBody RecruiterProfileRequest request) {
        return ResponseEntity.ok(
                profileService.createRecruiterProfile(request, CurrentUser.email()));
    }

    @PutMapping("/recruiter")
    public ResponseEntity<RecruiterProfileResponse> updateRecruiterProfile(
            @Valid @RequestBody RecruiterProfileRequest request) {
        return ResponseEntity.ok(
                profileService.saveRecruiterProfile(request, CurrentUser.email()));
    }
}
