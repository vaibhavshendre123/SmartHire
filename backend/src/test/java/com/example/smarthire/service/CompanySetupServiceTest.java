package com.example.smarthire.service;

import com.example.smarthire.dto.request.CompanyRequest;
import com.example.smarthire.dto.response.CompanyResponse;
import com.example.smarthire.entity.Company;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.CompanyVerificationStatus;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CompanyRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import com.example.smarthire.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Company setup.
 *
 * <p>The rules under test are the ones that make this more than a longer
 * form: that saving twice does not create two companies, that two companies
 * cannot claim one registration number, that the recruiter's display name
 * keeps working for everything that has not been migrated, and — most
 * importantly — that editing details never changes how verified a company
 * is. That last one is the difference between a verification that means
 * something and one that any typo can reset.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompanySetupServiceTest {

    private static final String EMAIL = "recruiter@acme.test";

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private RecruiterProfileRepository recruiterProfileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ResumeStorageService documentStorage;

    private CompanySetupService service;
    private RecruiterProfile recruiter;

    @BeforeEach
    void setUp() {
        service = new CompanySetupService(
                companyRepository, recruiterProfileRepository, userRepository, documentStorage);

        User user = new User();
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));

        recruiter = new RecruiterProfile();
        recruiter.setUser(user);
        recruiter.setCompanyName("Acme");
        when(recruiterProfileRepository.findByUserEmail(EMAIL))
                .thenReturn(Optional.of(recruiter));
        when(recruiterProfileRepository.save(any(RecruiterProfile.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Assigns an id to a brand-new row so later calls can tell "new" from
        // "existing", exactly as the identity column would.
        when(companyRepository.save(any(Company.class))).thenAnswer(invocation -> {
            Company company = invocation.getArgument(0);
            if (company.getId() == null) company.setId(11L);
            return company;
        });
        when(companyRepository.findByRegistrationNumberIgnoreCase(any()))
                .thenReturn(Optional.empty());
    }

    private CompanyRequest request() {
        CompanyRequest request = new CompanyRequest();
        request.setLegalName("Acme Technologies Pvt Ltd");
        request.setDisplayName("Acme Technologies");
        request.setRegistrationNumber("U12345MH2020PTC000001");
        request.setServices(List.of("  Cloud ", "cloud", "CLOUD", "Fintech"));
        request.setLocations(List.of(
                new CompanyRequest.Location("Pune", "Maharashtra", "India", true),
                new CompanyRequest.Location("Bengaluru", "Karnataka", "India", false)));
        return request;
    }

    @Nested
    @DisplayName("saving")
    class Saving {

        @Test
        @DisplayName("first save creates a company and links the recruiter to it")
        void firstSaveLinksRecruiter() {
            CompanyResponse response = service.save(EMAIL, request());

            assertThat(response.getId()).isEqualTo(11L);
            assertThat(recruiter.getCompany()).isNotNull();
            // Everything that renders a company from the profile — job cards,
            // dashboards — keeps working because the fallback stays in sync.
            assertThat(recruiter.getCompanyName()).isEqualTo("Acme Technologies");
            assertThat(response.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.UNVERIFIED);
        }

        @Test
        @DisplayName("a second save updates the same company instead of adding another")
        void secondSaveUpdatesSameRow() {
            service.save(EMAIL, request());

            CompanyRequest changed = request();
            changed.setDisplayName("Acme Technologies International");
            CompanyResponse response = service.save(EMAIL, changed);

            assertThat(response.getId()).isEqualTo(11L);
            assertThat(response.getDisplayName()).isEqualTo("Acme Technologies International");
        }

        @Test
        @DisplayName("a new company cannot take a registration number another one already has")
        void refusesDuplicateRegistrationNumber() {
            Company other = new Company();
            other.setId(99L);
            when(companyRepository.findByRegistrationNumberIgnoreCase("U12345MH2020PTC000001"))
                    .thenReturn(Optional.of(other));

            assertThatThrownBy(() -> service.save(EMAIL, request()))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("registration number");
        }

        @Test
        @DisplayName("services are trimmed and de-duplicated without losing their casing")
        void normalisesServices() {
            CompanyResponse response = service.save(EMAIL, request());

            // "Cloud", "cloud" and "CLOUD" are one entry; the first spelling
            // the person used is what is kept.
            assertThat(response.getServices()).containsExactly("Cloud", "Fintech");
        }

        @Test
        @DisplayName("editing details never changes how verified the company is")
        void editingDoesNotChangeVerification() {
            CompanyResponse saved = service.save(EMAIL, request());
            assertThat(saved.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.UNVERIFIED);

            // The company becomes verified by proving something — not by this
            // test's next call, which only edits text.
            recruiter.getCompany().setVerificationStatus(
                    CompanyVerificationStatus.DOMAIN_VERIFIED);

            CompanyRequest edit = request();
            edit.setAbout("Corrected the About text.");
            CompanyResponse response = service.save(EMAIL, edit);

            // A typo fix must not cost a verified company its status — and
            // typing a registration number must not grant one either.
            assertThat(response.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.DOMAIN_VERIFIED);
            assertThat(response.isCanPublishJobs()).isTrue();
        }
    }

    @Nested
    @DisplayName("publication")
    class Publication {

        @Test
        @DisplayName("an unverified company is told it cannot publish")
        void unverifiedCannotPublish() {
            CompanyResponse response = service.save(EMAIL, request());

            assertThat(response.isCanPublishJobs()).isFalse();
        }

        @Test
        @DisplayName("a domain-verified company can publish")
        void domainVerifiedCanPublish() {
            Company company = new Company();
            company.setId(11L);
            company.setDisplayName("Acme");
            company.setVerificationStatus(CompanyVerificationStatus.DOMAIN_VERIFIED);
            when(recruiterProfileRepository.findByUserEmail(EMAIL))
                    .thenReturn(Optional.of(withCompany(company)));

            assertThat(service.findForRecruiter(EMAIL).orElseThrow().isCanPublishJobs())
                    .isTrue();
        }

        @Test
        @DisplayName("a rejected company cannot publish, whatever else it has")
        void rejectedCannotPublish() {
            Company company = new Company();
            company.setId(11L);
            company.setDisplayName("Acme");
            company.setVerificationStatus(CompanyVerificationStatus.REJECTED);
            when(recruiterProfileRepository.findByUserEmail(EMAIL))
                    .thenReturn(Optional.of(withCompany(company)));

            CompanyResponse response = service.findForRecruiter(EMAIL).orElseThrow();

            assertThat(response.isCanPublishJobs()).isFalse();
            assertThat(response.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.REJECTED);
        }
    }

    @Nested
    @DisplayName("certificate")
    class Certificate {

        @Test
        @DisplayName("uploading before a company exists is a 404 with a way forward")
        void uploadWithoutCompany() {
            when(recruiterProfileRepository.findByUserEmail(EMAIL))
                    .thenReturn(Optional.of(withCompany(null)));

            assertThatThrownBy(() -> service.uploadCertificate(EMAIL, null))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("company");
        }

        @Test
        @DisplayName("a recruiter with no company is a company of one, not an error")
        void absentCompanyIsNotAnError() {
            when(recruiterProfileRepository.findByUserEmail(EMAIL))
                    .thenReturn(Optional.of(withCompany(null)));

            assertThat(service.findForRecruiter(EMAIL)).isEmpty();
        }
    }

    private RecruiterProfile withCompany(Company company) {
        recruiter.setCompany(company);
        return recruiter;
    }
}
