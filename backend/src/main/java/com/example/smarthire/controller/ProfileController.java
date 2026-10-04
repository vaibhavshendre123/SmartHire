package com.example.smarthire.controller;

import com.example.smarthire.dto.request.CandidateProfileRequest;
import com.example.smarthire.dto.request.RecruiterProfileRequest;
import com.example.smarthire.dto.response.CandidateProfileResponse;
import com.example.smarthire.dto.response.RecruiterProfileResponse;
import com.example.smarthire.service.ProfileService;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
