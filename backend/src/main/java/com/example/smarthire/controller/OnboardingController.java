package com.example.smarthire.controller;

import com.example.smarthire.dto.request.EducationRequest;
import com.example.smarthire.dto.request.ExperienceRequest;
import com.example.smarthire.dto.response.EducationResponse;
import com.example.smarthire.dto.response.ExperienceResponse;
import com.example.smarthire.dto.response.OnboardingStatusResponse;
import com.example.smarthire.service.OnboardingService;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Candidate onboarding.
 *
 * <p>Personal details and skills are <b>not</b> here — they belong to the
 * existing profile endpoints ({@code PUT /api/v1/profile/candidate}), which
 * already validate and normalise them. Duplicating those two steps in a
 * second controller would mean two places that decide what a valid profile
 * is, and they would drift. The wizard simply calls both sets of endpoints;
 * what lives here is only what has no home elsewhere: progress, and the two
 * lists.</p>
 */
@RestController
@RequestMapping("/api/v1/onboarding")
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    /**
     * GET /api/v1/onboarding/status
     *
     * <p>Cheap, and called by both the login redirect and the route guard, so
     * it must never 500 for a caller with no profile yet — hence the service
     * returning a fully-formed empty response rather than 404.</p>
     */
    @GetMapping("/status")
    public ResponseEntity<OnboardingStatusResponse> status() {
        return ResponseEntity.ok(onboardingService.status(CurrentUser.email()));
    }

    /** PUT /api/v1/onboarding/education — replaces the whole list. */
    @PutMapping("/education")
    public ResponseEntity<List<EducationResponse>> saveEducation(
            @RequestBody List<@Valid EducationRequest> entries) {
        return ResponseEntity.ok(onboardingService.saveEducation(CurrentUser.email(), entries));
    }

    /** PUT /api/v1/onboarding/experience — replaces the whole list. */
    @PutMapping("/experience")
    public ResponseEntity<List<ExperienceResponse>> saveExperience(
            @RequestBody List<@Valid ExperienceRequest> entries) {
        return ResponseEntity.ok(onboardingService.saveExperience(CurrentUser.email(), entries));
    }

    /** POST /api/v1/onboarding/complete */
    @PostMapping("/complete")
    public ResponseEntity<OnboardingStatusResponse> complete() {
        return ResponseEntity.ok(onboardingService.complete(CurrentUser.email()));
    }

    /** POST /api/v1/onboarding/skip */
    @PostMapping("/skip")
    public ResponseEntity<OnboardingStatusResponse> skip() {
        return ResponseEntity.ok(onboardingService.skip(CurrentUser.email()));
    }
}
