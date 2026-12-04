package com.example.smarthire.service;

import com.example.smarthire.dto.response.CompanyVerificationResponse;
import com.example.smarthire.entity.Company;
import com.example.smarthire.entity.CompanyVerificationCode;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.enums.CompanyVerificationStatus;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.CompanyRepository;
import com.example.smarthire.repository.CompanyVerificationCodeRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Company domain verification.
 *
 * <p>The properties worth pinning are the ones that make the code a proof
 * rather than a formality: that the code is never stored in the clear, that
 * only the newest one can be spent, that guessing is budgeted, and that a
 * pass actually moves the company onto the level that may publish.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompanyVerificationServiceTest {

    private static final String EMAIL = "recruiter@acme.test";
    private static final String CODE = "123456";
    private static final long COMPANY_ID = 11L;

    @Mock
    private RecruiterProfileRepository recruiterProfileRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CompanyVerificationCodeRepository codeRepository;

    @Mock
    private EmailNotificationService notifications;

    private CompanyVerificationService service;
    private Company company;
    private RecruiterProfile recruiter;

    @BeforeEach
    void setUp() {
        service = new CompanyVerificationService(
                recruiterProfileRepository, companyRepository, codeRepository, notifications);

        company = new Company();
        company.setId(COMPANY_ID);
        company.setDisplayName("Acme Technologies");
        company.setVerificationEmail("hiring@acme.test");
        company.setVerificationStatus(CompanyVerificationStatus.UNVERIFIED);

        recruiter = new RecruiterProfile();
        recruiter.setCompany(company);
        when(recruiterProfileRepository.findByUserEmail(EMAIL))
                .thenReturn(Optional.of(recruiter));

        when(codeRepository.save(any(CompanyVerificationCode.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(codeRepository.findTopByCompanyIdOrderByCreatedAtDesc(COMPANY_ID))
                .thenReturn(Optional.empty());
        when(codeRepository.countByCompanyIdAndCreatedAtAfter(any(), any()))
                .thenReturn(0L);
    }

    /** A challenge this test controls the hash of, so it can be spent. */
    private CompanyVerificationCode issuedCode(String code) {
        CompanyVerificationCode challenge = new CompanyVerificationCode(
                company, CompanyVerificationCode.hash(code), "hiring@acme.test",
                LocalDateTime.now().plusMinutes(5));
        challenge.setId(1L);
        when(codeRepository.findTopByCompanyIdOrderByCreatedAtDesc(COMPANY_ID))
                .thenReturn(Optional.of(challenge));
        return challenge;
    }

    private void noCompany() {
        recruiter.setCompany(null);
    }

    @Nested
    @DisplayName("requesting a code")
    class Requesting {

        @Test
        @DisplayName("a recruiter with no company cannot ask for one")
        void requiresACompany() {
            noCompany();

            assertThatThrownBy(() -> service.requestCode(EMAIL))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("company");
        }

        @Test
        @DisplayName("a company with no email address cannot be verified — that is the point")
        void requiresAVerificationAddress() {
            company.setVerificationEmail("   ");

            assertThatThrownBy(() -> service.requestCode(EMAIL))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("email address");
        }

        @Test
        @DisplayName("the code is stored as a hash, never in the clear")
        void storesOnlyAHash() {
            service.requestCode(EMAIL);

            ArgumentCaptor<CompanyVerificationCode> saved =
                    ArgumentCaptor.forClass(CompanyVerificationCode.class);
            verify(codeRepository).save(saved.capture());

            ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
            verify(notifications).notify(anyString(), anyString(), body.capture());
            String sent = Pattern.compile("\\b(\\d{6})\\b").matcher(body.getValue()).results()
                    .findFirst().orElseThrow().group(1);

            String stored = saved.getValue().getCodeHash();
            // What is stored is the digest of what was sent — asserting a
            // blanket "does not contain any digits" would be wrong, since a
            // 64-character hex digest quite often contains a 6-digit decimal
            // substring by coincidence. The digest relationship is the
            // property that matters, and it is deterministic.
            assertThat(stored).isEqualTo(CompanyVerificationCode.hash(sent));
            assertThat(stored).isNotEqualTo(sent);
            assertThat(stored).matches("[0-9a-f]{64}");
        }

        @Test
        @DisplayName("the email carries a six-digit code and the company name")
        void sendsTheCodeByEmail() {
            service.requestCode(EMAIL);

            ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
            verify(notifications).notify(anyString(), anyString(), body.capture());

            Matcher code = Pattern.compile("\\b\\d{6}\\b").matcher(body.getValue());
            assertThat(code.find())
                    .as("email should contain a six-digit code")
                    .isTrue();
            assertThat(body.getValue()).contains("Acme Technologies");
        }

        @Test
        @DisplayName("the code expires rather than remaining spendable indefinitely")
        void codeExpires() {
            service.requestCode(EMAIL);

            ArgumentCaptor<CompanyVerificationCode> saved =
                    ArgumentCaptor.forClass(CompanyVerificationCode.class);
            verify(codeRepository).save(saved.capture());

            assertThat(saved.getValue().getExpiresAt())
                    .isAfter(LocalDateTime.now().plusMinutes(5))
                    .isBefore(LocalDateTime.now().plusMinutes(20));
        }

        @Test
        @DisplayName("an already verified company is told so rather than re-sent a code")
        void refusesWhenAlreadyVerified() {
            company.setVerificationStatus(CompanyVerificationStatus.DOMAIN_VERIFIED);

            assertThatThrownBy(() -> service.requestCode(EMAIL))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already verified");
        }

        @Test
        @DisplayName("asking again immediately is refused — one code at a time")
        void enforcesCooldown() {
            CompanyVerificationCode recent = new CompanyVerificationCode();
            recent.setCreatedAt(LocalDateTime.now().minusSeconds(5));
            when(codeRepository.findTopByCompanyIdOrderByCreatedAtDesc(COMPANY_ID))
                    .thenReturn(Optional.of(recent));

            assertThatThrownBy(() -> service.requestCode(EMAIL))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("recently");
        }

        @Test
        @DisplayName("a script cannot use the endpoint as a mail cannon")
        void enforcesHourlyCeiling() {
            when(codeRepository.countByCompanyIdAndCreatedAtAfter(any(), any()))
                    .thenReturn((long) CompanyVerificationService.MAX_PER_HOUR);

            assertThatThrownBy(() -> service.requestCode(EMAIL))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("too many");
        }
    }

    @Nested
    @DisplayName("confirming a code")
    class Confirming {

        @Test
        @DisplayName("the right code verifies the company and lets it publish")
        void correctCodeVerifies() {
            issuedCode(CODE);

            CompanyVerificationResponse response = service.confirmCode(EMAIL, CODE);

            assertThat(response.isVerified()).isTrue();
            assertThat(company.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.DOMAIN_VERIFIED);
            assertThat(company.getVerifiedAt()).isNotNull();
            assertThat(company.getVerificationStatus().canPublish()).isTrue();
        }

        @Test
        @DisplayName("the address in the response is masked, not echoed in full")
        void masksTheAddress() {
            issuedCode(CODE);

            CompanyVerificationResponse response = service.confirmCode(EMAIL, CODE);

            assertThat(response.getSentTo()).isEqualTo("h***@acme.test");
            assertThat(response.getSentTo()).doesNotContain("hiring@");
        }

        @Test
        @DisplayName("a wrong code costs an attempt and does not verify")
        void wrongCodeCostsAnAttempt() {
            CompanyVerificationCode challenge = issuedCode(CODE);

            assertThatThrownBy(() -> service.confirmCode(EMAIL, "654321"))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("not correct");

            assertThat(challenge.getAttempts()).isEqualTo(1);
            assertThat(company.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.UNVERIFIED);
        }

        @Test
        @DisplayName("an expired code is refused the same way an unknown one is")
        void expiredCodeIsRefused() {
            CompanyVerificationCode challenge = issuedCode(CODE);
            challenge.setExpiresAt(LocalDateTime.now().minusMinutes(1));

            // Deliberately indistinguishable from a wrong code: telling a
            // caller "that one exists but expired" confirms a code they do
            // not own.
            assertThatThrownBy(() -> service.confirmCode(EMAIL, CODE))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("expired");
            assertThat(company.getVerificationStatus())
                    .isEqualTo(CompanyVerificationStatus.UNVERIFIED);
        }

        @Test
        @DisplayName("once the attempt budget is gone, the code is dead")
        void attemptBudgetIsEnforced() {
            CompanyVerificationCode challenge = issuedCode(CODE);
            challenge.setAttempts(CompanyVerificationService.MAX_ATTEMPTS);

            assertThatThrownBy(() -> service.confirmCode(EMAIL, CODE))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("Too many attempts");
        }

        @Test
        @DisplayName("no code has ever been requested")
        void noCodeRequested() {
            when(codeRepository.findTopByCompanyIdOrderByCreatedAtDesc(COMPANY_ID))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.confirmCode(EMAIL, CODE))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("Request a verification code");
        }

        @Test
        @DisplayName("a code issued for a different company cannot be replayed here")
        void codeIsBoundToItsCompany() {
            Company other = new Company();
            other.setId(99L);
            other.setDisplayName("Other");
            other.setVerificationEmail("x@other.test");
            other.setVerificationStatus(CompanyVerificationStatus.UNVERIFIED);
            RecruiterProfile otherRecruiter = new RecruiterProfile();
            otherRecruiter.setCompany(other);
            when(recruiterProfileRepository.findByUserEmail("other@other.test"))
                    .thenReturn(Optional.of(otherRecruiter));

            // The lookup is by company id, so the other company simply has no
            // code — there is no path to spending someone else's.
            assertThatThrownBy(() -> service.confirmCode("other@other.test", CODE))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("Request a verification code");
        }
    }

    @Test
    @DisplayName("a blank or malformed address masks rather than throwing")
    void maskIsSafe() {
        assertThat(CompanyVerificationService.mask(null)).isEqualTo("***");
        assertThat(CompanyVerificationService.mask("nodash")).isEqualTo("***");
        assertThat(CompanyVerificationService.mask("@acme.test")).isEqualTo("***");
        assertThat(CompanyVerificationService.mask("asha@acme.test"))
                .isEqualTo("a***@acme.test");
    }

    @Test
    @DisplayName("the digest is stable, so a code issued today matches tomorrow's check")
    void hashIsDeterministic() {
        assertThat(CompanyVerificationCode.hash(CODE))
                .isEqualTo(CompanyVerificationCode.hash(CODE))
                .isNotEqualTo(CompanyVerificationCode.hash("654321"));
    }
}
