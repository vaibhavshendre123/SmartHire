package com.example.smarthire.controller;

import com.example.smarthire.dto.response.CandidateDashboardResponse;
import com.example.smarthire.dto.response.RecruiterDashboardResponse;
import com.example.smarthire.service.DashboardService;
import com.example.smarthire.util.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard aggregates.
 *
 * <p>Role gating lives in {@code SecurityConfig}: {@code /dashboard/candidate}
 * requires CANDIDATE, everything else under this path requires RECRUITER or
 * ADMIN. Both handlers then scope the data to {@link CurrentUser} — a
 * recruiter cannot ask for somebody else's numbers by changing a parameter,
 * because there is no parameter to change.</p>
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /** Profile completion, application counts, recent activity, matches. */
    @GetMapping("/candidate")
    public ResponseEntity<CandidateDashboardResponse> candidateDashboard() {
        return ResponseEntity.ok(dashboardService.candidateDashboard(CurrentUser.email()));
    }

    /** Job counts, pipeline counts and the most recent rows for one account. */
    @GetMapping("/recruiter")
    public ResponseEntity<RecruiterDashboardResponse> recruiterDashboard() {
        return ResponseEntity.ok(dashboardService.recruiterDashboard(CurrentUser.email()));
    }
}
