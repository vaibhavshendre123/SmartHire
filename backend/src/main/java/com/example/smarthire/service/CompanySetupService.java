package com.example.smarthire.service;

import com.example.smarthire.dto.request.CompanyRequest;
import com.example.smarthire.dto.response.CompanyResponse;
import com.example.smarthire.entity.Company;
import com.example.smarthire.entity.CompanyLocation;
import com.example.smarthire.entity.CompanyService;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CompanyRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import com.example.smarthire.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The company setup and its certificate.
 *
 * <h2>Why the recruiter is linked, not replaced</h2>
 *
 * <p>Saving a company attaches the recruiter to it and leaves their own
 * profile intact. {@code companyName} is kept in sync with the display name
 * so everything that renders a company today keeps working — including the
 * candidate-facing job cards, which read it from the profile — while the
 * structured record becomes the thing verification attaches to.</p>
 *
 * <h2>What saving does to verification status</h2>
 *
 * <p>Nothing, deliberately. Editing a company's details must not quietly
 * downgrade a verified organization because someone corrected a typo in the
 * About text, nor upgrade an unverified one because a registration number
 * was typed. Status changes come from proving something — a delivered email,
 * a reviewed document — never from a form submission.</p>
 */
@Service
public class CompanySetupService {

    private final CompanyRepository companyRepository;
    private final RecruiterProfileRepository recruiterProfileRepository;
    private final UserRepository userRepository;
    private final ResumeStorageService documentStorage;

    public CompanySetupService(CompanyRepository companyRepository,
                          RecruiterProfileRepository recruiterProfileRepository,
                          UserRepository userRepository,
                          ResumeStorageService documentStorage) {
        this.companyRepository = companyRepository;
        this.recruiterProfileRepository = recruiterProfileRepository;
        this.userRepository = userRepository;
        this.documentStorage = documentStorage;
    }

    /** The recruiter's company, or empty when they are a company of one. */
    @Transactional(readOnly = true)
    public Optional<CompanyResponse> findForRecruiter(String email) {
        return recruiterProfileRepository.findByUserEmail(email)
                .map(RecruiterProfile::getCompany)
                .filter(company -> company != null)
                .map(this::toResponse);
    }

    /**
     * Creates or updates the recruiter's company.
     *
     * <p>First save creates and links; every save after that updates the same
     * row. There is no separate "create company" endpoint because from the
     * recruiter's point of view there is exactly one company — theirs — and
     * making them choose between two verbs for one intent is how a client
     * ends up with a create button that 409s on the second press.</p>
     */
    @Transactional
    public CompanyResponse save(String email, CompanyRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + email));

        RecruiterProfile recruiter = recruiterProfileRepository.findByUserEmail(email)
                .orElseGet(() -> {
                    RecruiterProfile created = new RecruiterProfile();
                    created.setUser(user);
                    created.setCreatedAt(LocalDateTime.now());
                    return created;
                });

        Company company = recruiter.getCompany();
        boolean isNew = company == null;
        if (isNew) {
            company = new Company();
            company.setVerificationStatus(
                    com.example.smarthire.enums.CompanyVerificationStatus.UNVERIFIED);
        }

        // Refuse a second company claiming the same registration identifier.
        // Two rows with one CIN would split that company's verification
        // history in two, and the next reviewer would see half of it.
        //
        // The id is captured first because `company` is reassigned below when
        // the row is persisted, and a lambda cannot close over a non-final
        // local.
        final Long thisId = company.getId();
        trimToNull(request.getRegistrationNumber()).ifPresent(number ->
                companyRepository.findByRegistrationNumberIgnoreCase(number)
                        .filter(other -> !other.getId().equals(thisId))
                        .ifPresent(existing -> {
                            throw new ConflictException(
                                    "Another company is already registered with that registration number");
                        }));

        apply(company, request);

        if (isNew) {
            company = companyRepository.save(company);
        }
        recruiter.setCompany(company);
        // Display fallback for every component that still reads the profile.
        recruiter.setCompanyName(company.getDisplayName());
        recruiterProfileRepository.save(recruiter);

        return toResponse(companyRepository.save(company));
    }

    /**
     * Stores a registration certificate against the company.
     *
     * <p>The file is written before the row is committed, and the replaced
     * file is deleted after — see {@code ProfileService#saveResume} for the
     * full argument. Deleting first would leave a verified-looking company
     * pointing at nothing if the commit failed.</p>
     */
    @Transactional
    public CompanyResponse uploadCertificate(String email, MultipartFile file) throws IOException {
        Company company = requireCompany(email);

        ResumeStorageService.StoredResume stored = documentStorage.store(file);
        String replaced = company.getCertStoredName();

        try {
            company.setCertStoredName(stored.storedName());
            company.setCertOriginalName(stored.originalName());
            company.setCertContentType(stored.contentType());
            company.setCertSizeBytes(stored.sizeBytes());
            company.setCertUploadedAt(LocalDateTime.now());
            Company saved = companyRepository.save(company);
            deleteAfterCommit(replaced, stored.storedName());
            return toResponse(saved);
        } catch (RuntimeException | Error failed) {
            documentStorage.delete(stored.storedName());
            throw failed;
        }
    }

    @Transactional
    public CompanyResponse deleteCertificate(String email) {
        Company company = requireCompany(email);
        String removed = company.getCertStoredName();

        company.setCertStoredName(null);
        company.setCertOriginalName(null);
        company.setCertContentType(null);
        company.setCertSizeBytes(null);
        company.setCertUploadedAt(null);

        Company saved = companyRepository.save(company);
        deleteAfterCommit(removed, null);
        return toResponse(saved);
    }

    /**
     * The company a write is aimed at.
     *
     * @throws NotFoundException when the recruiter has not set one up — the
     *         certificate endpoints have nothing to attach to otherwise.
     */
    private Company requireCompany(String email) {
        return recruiterProfileRepository.findByUserEmail(email)
                .map(RecruiterProfile::getCompany)
                .filter(company -> company != null)
                .orElseThrow(() -> new NotFoundException(
                        "Set up your company details before uploading a certificate"));
    }

    /* ------------------------------ internals ----------------------------- */

    private void apply(Company company, CompanyRequest request) {
        company.setLegalName(request.getLegalName().trim());
        company.setDisplayName(request.getDisplayName().trim());
        company.setWebsite(trimToNull(request.getWebsite()).orElse(null));
        company.setIndustry(trimToNull(request.getIndustry()).orElse(null));
        company.setEmployeeCountBand(trimToNull(request.getEmployeeCountBand()).orElse(null));
        company.setFoundedYear(request.getFoundedYear());
        company.setAbout(trimToNull(request.getAbout()).orElse(null));
        company.setRegistrationNumber(trimToNull(request.getRegistrationNumber()).orElse(null));
        company.setVerificationEmail(trimToNull(request.getVerificationEmail()).orElse(null));

        // Locations replace wholesale, exactly like the onboarding lists: the
        // client submits what it can see, and the server works out the
        // difference. A client computing deletions is how entries go missing.
        company.getLocations().clear();
        for (CompanyRequest.Location location : request.getLocations()) {
            CompanyLocation entity = new CompanyLocation();
            entity.setCompany(company);
            entity.setCity(location.city().trim());
            entity.setState(trimToNull(location.state()).orElse(null));
            entity.setCountry(location.country().trim());
            entity.setHeadQuarters(location.headQuarters());
            company.getLocations().add(entity);
        }

        // Services are normalised on write — trimmed, lower-cased for
        // comparison, de-duplicated — but kept with their first-seen casing,
        // so "Kubernetes" and "kubernetes" are one entry that still reads the
        // way the person who typed it meant.
        company.getServices().clear();
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : request.getServices()) {
            if (raw == null || raw.isBlank()) continue;
            String name = raw.trim();
            if (name.length() > 100) name = name.substring(0, 100);
            if (seen.add(name.toLowerCase(Locale.ROOT))) {
                CompanyService entry = new CompanyService();
                entry.setCompany(company);
                entry.setName(name);
                company.getServices().add(entry);
            }
        }
    }

    private void deleteAfterCommit(String from, String keep) {
        if (from == null || from.isBlank() || from.equals(keep)) {
            return;
        }
        if (!org.springframework.transaction.support.TransactionSynchronizationManager
                .isSynchronizationActive()) {
            documentStorage.delete(from);
            return;
        }
        org.springframework.transaction.support.TransactionSynchronizationManager
                .registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        documentStorage.delete(from);
                    }
                });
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
        response.setCertificateFileName(company.getCertOriginalName());
        response.setCertificateSizeBytes(company.getCertSizeBytes());
        response.setCertificateUploadedAt(company.getCertUploadedAt());
        // Computed here, not stored: a single definition of "may this company
        // publish" that the UI, the gate and the tests all read.
        response.setCanPublishJobs(company.getVerificationStatus().canPublish());
        response.setLocations(company.getLocations().stream()
                .map(location -> new CompanyResponse.Location(
                        location.getCity(), location.getState(),
                        location.getCountry(), location.isHeadQuarters()))
                .toList());
        response.setServices(company.getServices().stream()
                .map(CompanyService::getName)
                .toList());
        return response;
    }

    private static java.util.Optional<String> trimToNull(String value) {
        return value == null || value.isBlank()
                ? java.util.Optional.empty()
                : java.util.Optional.of(value.trim());
    }
}
