package com.example.smarthire.controller;

import com.example.smarthire.dto.request.CompanyReviewRequest;
import com.example.smarthire.dto.response.CompanyResponse;
import com.example.smarthire.service.CompanyReviewService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * The administrator surface: reviewing company verification documents.
 *
 * <p>Deliberately small. There is exactly one thing a human has to do that a
 * machine cannot — read a registration document and decide whether it belongs
 * to the company that uploaded it — and this controller is that and nothing
 * else. Broader administrative powers belong behind the same
 * {@code /api/v1/admin} prefix whenever they arrive, so the authorization
 * rule for them is written in one place in {@code SecurityConfig}.</p>
 *
 * <p>Every route here is {@code hasAuthority("ADMIN")}, and registration has
 * never been able to produce an ADMIN — the only way in is the environment
 * bootstrap. That combination is what makes the rule meaningful: a route is
 * only as private as the weakest account that can hold its role.</p>
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final CompanyReviewService reviewService;

    public AdminController(CompanyReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /** GET /api/v1/admin/companies/pending — documents waiting to be read. */
    @GetMapping("/companies/pending")
    public ResponseEntity<List<CompanyResponse>> pending() {
        return ResponseEntity.ok(reviewService.pending());
    }

    /** POST /api/v1/admin/companies/{id}/approve — grants full verification. */
    @PostMapping("/companies/{id}/approve")
    public ResponseEntity<CompanyResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(reviewService.approve(id));
    }

    /** POST /api/v1/admin/companies/{id}/reject — refuses, with a reason. */
    @PostMapping("/companies/{id}/reject")
    public ResponseEntity<CompanyResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody CompanyReviewRequest request) {
        return ResponseEntity.ok(reviewService.reject(id, request.getReason()));
    }
}
