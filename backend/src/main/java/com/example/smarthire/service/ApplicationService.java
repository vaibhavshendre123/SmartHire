package com.example.smarthire.service;

import com.example.smarthire.dto.response.ApplicationResponse;
import com.example.smarthire.entity.Application;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.ApplicationRepository;
import com.example.smarthire.repository.JobRepository;
import com.example.smarthire.repository.CandidateProfileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ApplicationService {

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    public ApplicationResponse applyApplication(Long jobId, String candidateEmail) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found with id: " + jobId));

        CandidateProfile candidate = candidateProfileRepository.findByUserEmail(candidateEmail)
                .orElseThrow(() -> new NotFoundException("Candidate profile not found with email: " + candidateEmail));

        // Duplicate application is a state conflict, not a malformed request.
        if (applicationRepository.existsByJobIdAndCandidateId(jobId, candidate.getId())) {
            throw new ConflictException("You have already applied for this job");
        }

        // Calculate match score
        int matchScore = calculateMatchScore(candidate.getSkills(), job.getRequiredSkills());

        Application application = new Application();
        application.setJob(job);
        application.setCandidate(candidate);
        application.setStatus(ApplicationStatus.APPLIED);
        application.setMatchScore(matchScore);
        application.setAppliedAt(LocalDateTime.now());

        Application saved = applicationRepository.save(application);
        return toResponse(saved);
    }

    public List<ApplicationResponse> getMyApplications(String candidateEmail) {
        return applicationRepository.findByCandidateUserEmail(candidateEmail).stream()
                .sorted(Comparator.comparingInt(Application::getMatchScore).reversed())
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<ApplicationResponse> getApplicationsForJob(Long jobId) {
        return applicationRepository.findByJobId(jobId).stream()
                .sorted(Comparator.comparingInt(Application::getMatchScore).reversed())
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /** Used by controllers for ownership checks before mutating an application. */
    public Long findJobIdForApplication(Long applicationId) {
        return applicationRepository.findById(applicationId)
                .map(app -> app.getJob().getId())
                .orElseThrow(() -> new NotFoundException("Application not found with id: " + applicationId));
    }

    private ApplicationResponse toResponse(Application app) {
        ApplicationResponse response = new ApplicationResponse();
        response.setId(app.getId());
        response.setJobId(app.getJob() != null ? app.getJob().getId() : null);
        response.setJobTitle(app.getJob().getTitle());
        response.setStatus(app.getStatus().name());
        response.setMatchScore(app.getMatchScore());
        response.setAppliedAt(app.getAppliedAt());
        return response;
    }

    public ApplicationResponse updateApplicationStatus(Long id, ApplicationStatus status) {
        Application application = applicationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Application not found with id: " + id));

        application.setStatus(status);
        Application saved = applicationRepository.save(application);
        return toResponse(saved);
    }

    private int calculateMatchScore(String candidateSkills, String jobSkills) {
        if (candidateSkills == null || candidateSkills.isBlank() || jobSkills == null || jobSkills.isBlank()) {
            return 0;
        }
        Set<String> candSet = Arrays.stream(candidateSkills.split(","))
                .map(String::trim).map(String::toLowerCase).collect(Collectors.toSet());
        Set<String> jobSet = Arrays.stream(jobSkills.split(","))
                .map(String::trim).map(String::toLowerCase).collect(Collectors.toSet());
        candSet.retainAll(jobSet);
        if (jobSet.isEmpty()) return 0;
        return (int) ((candSet.size() / (double) jobSet.size()) * 100);
    }
}