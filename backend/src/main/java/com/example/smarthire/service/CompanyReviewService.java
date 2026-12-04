package com.example.smarthire.service;

import com.example.smarthire.dto.request.CompanyReviewRequest;
import com.example.smarthire.dto.response.CompanyResponse;
import com.example.smarthire.entity.Company;
import com.example.smarthire.enums.CompanyVerificationStatus;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CompanyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Human review of company verification.
 *
 * <p>The last rung of the ladder: a person reads the registration document a
 * company uploaded and decides. Domain verification — the automated rung —
 * proves somebody can receive mail at a domain; only this proves the legal
 * entity is who it claims to be, which is why it is worth a person's time
 * and cannot be automated away.</p>
 *
 * <p>Rejection takes a reason and keeps it. A rejected company that simply
 * vanishes produces a support ticket and a re-registration; one that can be
 * told what was wrong can be fixed and resubmitted.</p>
 */
@Service
public class CompanyReviewService {

    private final CompanyRepository companyRepository;

    public CompanyReviewService(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    /**
     * Companies with a document waiting to be read.
     *
     * <p>Only those that uploaded something: an UNVERIFIED company with no
     * document has nothing to review, and putting it in a queue would make
     * the queue a list of everyone who ever signed up rather than of the
     * work actually pending.</p>
     */
    @Transactional(readOnly = true)
    public List<CompanyResponse> pending() {
        return companyRepository
                .findByCertStoredNameIsNotNullAndVerificationStatusIn(
                        List.of(CompanyVerificationStatus.UNVERIFIED,
                                CompanyVerificationStatus.REJECTED))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /** Grants the strongest status. Cleared of any earlier rejection. */
    @Transactional
    public CompanyResponse approve(Long companyId) {
        Company company = require(companyId);
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company.setVerifiedAt(LocalDateTime.now());
        company.setRejectionReason(null);
        return toResponse(companyRepository.save(company));
    }

    /**
     * Refuses a company, recording why.
     *
     * <p>{@code verifiedAt} is deliberately left alone when rejecting: it is
     * a record of when the company <i>was</i> verified, and overwriting
     * history with the moment it fell out of favour would make the column
     * mean "last time anything changed" instead.</p>
     */
    @Transactional
    public CompanyResponse reject(Long companyId, String reason) {
        Company company = require(companyId);
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A rejection needs a reason");
        }
        company.setVerificationStatus(CompanyVerificationStatus.REJECTED);
        company.setRejectionReason(reason.trim());
        return toResponse(companyRepository.save(company));
    }

    private Company require(Long companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new NotFoundException("Company not found with id: " + companyId));
    }

    private CompanyResponse toResponse(Company company) {
        CompanyResponse response = new CompanyResponse();
        response.setId(company.getId());
        response.setLegalName(company.getLegalName());
        response.setDisplayName(company.getDisplayName());
        response.setWebsite(company.getWebsite());
        response.setIndustry(company.getIndustry());
        response.setEmployeeCountBand(company.getEmployeeCountBand());
        response.setFoundedYear(company.getFoundedYear());
        response.setAbout(company.getAbout());
        response.setRegistrationNumber(company.getRegistrationNumber());
        response.setVerificationEmail(company.getVerificationEmail());
        response.setVerificationStatus(company.getVerificationStatus());
        response.setRejectionReason(company.getRejectionReason());
        response.setVerifiedAt(company.getVerifiedAt());
        // The document's display name, never the generated name on disk — the
        // queue is read by humans who need to know what they are opening.
        response.setCertificateFileName(company.getCertOriginalName());
        response.setCertificateSizeBytes(company.getCertSizeBytes());
        response.setCertificateUploadedAt(company.getCertUploadedAt());
        response.setCanPublishJobs(company.getVerificationStatus().canPublish());
        response.setLocations(company.getLocations().stream()
                .map(location -> new CompanyResponse.Location(
                        location.getCity(), location.getState(),
                        location.getCountry(), location.isHeadQuarters()))
                .toList());
        response.setServices(company.getServices().stream()
                .map(entry -> entry.getName())
                .toList());
        return response;
    }
}
