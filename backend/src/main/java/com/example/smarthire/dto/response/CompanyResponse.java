package com.example.smarthire.dto.response;

import com.example.smarthire.enums.CompanyVerificationStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A company, as returned to its own recruiters. */
public class CompanyResponse {

    private Long id;
    private String legalName;
    private String displayName;
    private String website;
    private String industry;
    private String employeeCountBand;
    private Integer foundedYear;
    private String about;
    private String registrationNumber;
    private String verificationEmail;

    private CompanyVerificationStatus verificationStatus;
    private String rejectionReason;
    private LocalDateTime verifiedAt;

    /** Certificate metadata — never the generated name on disk. */
    private String certificateFileName;
    private Long certificateSizeBytes;
    private LocalDateTime certificateUploadedAt;

    /** What the recruiter may do, computed server-side so the UI cannot disagree. */
    private boolean canPublishJobs;

    private List<Location> locations = new ArrayList<>();
    private List<String> services = new ArrayList<>();

    public record Location(String city, String state, String country, boolean headQuarters) {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getEmployeeCountBand() { return employeeCountBand; }
    public void setEmployeeCountBand(String employeeCountBand) { this.employeeCountBand = employeeCountBand; }
    public Integer getFoundedYear() { return foundedYear; }
    public void setFoundedYear(Integer foundedYear) { this.foundedYear = foundedYear; }
    public String getAbout() { return about; }
    public void setAbout(String about) { this.about = about; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getVerificationEmail() { return verificationEmail; }
    public void setVerificationEmail(String verificationEmail) { this.verificationEmail = verificationEmail; }
    public CompanyVerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(CompanyVerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(LocalDateTime verifiedAt) { this.verifiedAt = verifiedAt; }
    public String getCertificateFileName() { return certificateFileName; }
    public void setCertificateFileName(String certificateFileName) { this.certificateFileName = certificateFileName; }
    public Long getCertificateSizeBytes() { return certificateSizeBytes; }
    public void setCertificateSizeBytes(Long certificateSizeBytes) { this.certificateSizeBytes = certificateSizeBytes; }
    public LocalDateTime getCertificateUploadedAt() { return certificateUploadedAt; }
    public void setCertificateUploadedAt(LocalDateTime certificateUploadedAt) { this.certificateUploadedAt = certificateUploadedAt; }
    public boolean isCanPublishJobs() { return canPublishJobs; }
    public void setCanPublishJobs(boolean canPublishJobs) { this.canPublishJobs = canPublishJobs; }
    public List<Location> getLocations() { return locations; }
    public void setLocations(List<Location> locations) { this.locations = locations; }
    public List<String> getServices() { return services; }
    public void setServices(List<String> services) { this.services = services; }
}
