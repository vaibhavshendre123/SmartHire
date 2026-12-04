package com.example.smarthire.controller;

import com.example.smarthire.dto.request.CompanyRequest;
import com.example.smarthire.dto.request.VerifyCodeRequest;
import com.example.smarthire.dto.response.CompanyResponse;
import com.example.smarthire.dto.response.CompanyVerificationResponse;
import com.example.smarthire.service.CompanySetupService;
import com.example.smarthire.service.CompanyVerificationService;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;

/**
 * Company setup for recruiters.
 *
 * <p>Two endpoints do most of the work: one to read the company, one to save
 * it. That is deliberate — a recruiter has exactly one company, so there is
 * no id in the path to address anything by, and no list to page. The
 * certificate endpoints hang off the same resource for the same reason.</p>
 */
@RestController
@RequestMapping("/api/v1/company")
public class CompanyController {

    private final CompanySetupService companySetupService;
    private final CompanyVerificationService verificationService;

    public CompanyController(CompanySetupService companySetupService,
                             CompanyVerificationService verificationService) {
        this.companySetupService = companySetupService;
        this.verificationService = verificationService;
    }

    /**
     * GET /api/v1/company
     *
     * <p>204 rather than 404 when there is nothing yet. "You have no company"
     * is not an error — it is the state every new recruiter starts in, and
     * making the client treat a normal starting condition as a failure is how
     * empty states end up logged as problems.</p>
     */
    @GetMapping
    public ResponseEntity<CompanyResponse> getCompany() {
        Optional<CompanyResponse> company = companySetupService.findForRecruiter(CurrentUser.email());
        return company.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** PUT /api/v1/company — creates on first save, updates after that. */
    @PutMapping
    public ResponseEntity<CompanyResponse> saveCompany(@Valid @RequestBody CompanyRequest request) {
        return ResponseEntity.ok(companySetupService.save(CurrentUser.email(), request));
    }

    @PostMapping("/certificate")
    public ResponseEntity<CompanyResponse> uploadCertificate(
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(companySetupService.uploadCertificate(CurrentUser.email(), file));
    }

    @DeleteMapping("/certificate")
    public ResponseEntity<CompanyResponse> deleteCertificate() {
        return ResponseEntity.ok(companySetupService.deleteCertificate(CurrentUser.email()));
    }

    /* ----------------------------- Verification ---------------------------- */

    /**
     * POST /api/v1/company/verify/request
     *
     * <p>Sends a code to the company's verification address. The response
     * tells the client where it went — masked — and when it expires, so the
     * confirm screen can count down without asking again.</p>
     */
    @PostMapping("/verify/request")
    public ResponseEntity<CompanyVerificationResponse> requestCode() {
        return ResponseEntity.ok(
                verificationService.requestCode(CurrentUser.email()));
    }

    /** POST /api/v1/company/verify/confirm */
    @PostMapping("/verify/confirm")
    public ResponseEntity<CompanyVerificationResponse> confirmCode(
            @Valid @RequestBody VerifyCodeRequest request) {
        return ResponseEntity.ok(
                verificationService.confirmCode(CurrentUser.email(), request.getCode()));
    }
}
