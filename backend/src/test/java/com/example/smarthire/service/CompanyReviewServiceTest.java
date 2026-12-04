package com.example.smarthire.service;

import com.example.smarthire.dto.response.CompanyResponse;
import com.example.smarthire.entity.Company;
import com.example.smarthire.enums.CompanyVerificationStatus;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The human half of company verification.
 *
 * <p>Approving is the only way a company reaches the status its candidates
 * are told means something, so the assertions are about what that does to the
 * row: it grants publication, it clears an earlier refusal, and it records
 * when. Refusing is tested for the two things a reviewer's mistake would
 * otherwise hide — that a reason is mandatory, and that the earlier
 * verification date survives.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompanyReviewServiceTest {

    @Mock
    private CompanyRepository companyRepository;

    private CompanyReviewService service;

    @BeforeEach
    void setUp() {
        service = new CompanyReviewService(companyRepository);
    }

    private Company company(CompanyVerificationStatus status) {
        Company company = new Company();
        company.setId(11L);
        company.setLegalName("Acme Technologies Pvt Ltd");
        company.setDisplayName("Acme Technologies");
        company.setVerificationStatus(status);
        return company;
    }

    private void given(Company company) {
        when(companyRepository.findById(11L)).thenReturn(Optional.of(company));
        when(companyRepository.save(any(Company.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("approving grants the strongest status and lets the company publish")
    void approveGrantsVerified() {
        Company company = company(CompanyVerificationStatus.UNVERIFIED);
        company.setRejectionReason("Earlier attempt was unclear");
        given(company);

        CompanyResponse response = service.approve(11L);

        assertThat(response.getVerificationStatus()).isEqualTo(CompanyVerificationStatus.VERIFIED);
        assertThat(response.isCanPublishJobs()).isTrue();
        assertThat(response.getVerifiedAt()).isNotNull();
        // The old reason is cleared: showing a company a refusal it has since
        // resolved is how a support ticket gets filed.
        assertThat(response.getRejectionReason()).isNull();
    }

    @Test
    @DisplayName("refusing requires a reason — 'declined' alone sends people back to guess")
    void rejectNeedsAReason() {
        Company company = company(CompanyVerificationStatus.UNVERIFIED);
        given(company);

        assertThatThrownBy(() -> service.reject(11L, "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reason");

        verify(companyRepository, never()).save(any(Company.class));
    }

    @Test
    @DisplayName("refusing records the reason and blocks publication")
    void rejectRecordsReason() {
        Company company = company(CompanyVerificationStatus.UNVERIFIED);
        company.setVerifiedAt(LocalDateTime.now().minusDays(30));
        given(company);

        CompanyResponse response = service.reject(11L, "The certificate name does not match the legal name.");

        assertThat(response.getVerificationStatus()).isEqualTo(CompanyVerificationStatus.REJECTED);
        assertThat(response.getRejectionReason())
                .isEqualTo("The certificate name does not match the legal name.");
        assertThat(response.isCanPublishJobs()).isFalse();
        // History is history: verifiedAt records when it *was* verified, so it
        // is not overwritten by the moment it fell out of favour.
        assertThat(response.getVerifiedAt()).isEqualTo(company.getVerifiedAt());
    }

    @Test
    @DisplayName("an unknown company is a 404, not a silent success")
    void unknownCompanyIs404() {
        when(companyRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approve(404L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("the queue is driven by which companies have a document to read")
    void pendingQueueComesFromTheRepository() {
        when(companyRepository.findByCertStoredNameIsNotNullAndVerificationStatusIn(any()))
                .thenReturn(List.of(company(CompanyVerificationStatus.UNVERIFIED)));

        List<CompanyResponse> pending = service.pending();

        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getDisplayName()).isEqualTo("Acme Technologies");
    }
}
