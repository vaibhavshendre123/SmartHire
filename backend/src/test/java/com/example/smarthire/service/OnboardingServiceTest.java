package com.example.smarthire.service;

import com.example.smarthire.dto.request.EducationRequest;
import com.example.smarthire.dto.request.ExperienceRequest;
import com.example.smarthire.dto.response.OnboardingStatusResponse;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.ExperienceType;
import com.example.smarthire.enums.Role;
import com.example.smarthire.repository.CandidateProfileRepository;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The onboarding state machine.
 *
 * <p>The redirect decision — "should this person be sent to the wizard?" — is
 * asserted directly through {@code isPending()}, because that single boolean
 * is what both the login redirect and the route guard consume. If it ever
 * returns true for a recruiter, they land in a wizard they cannot complete
 * and are bounced back, forever; that loop is worth a test.</p>
 */
@ExtendWith(MockitoExtension.class)
// Lenient because the given* helpers stub both the lookup and the save for
// every test, while each test exercises one of them. Requiring every stub to
// be consumed would mean six helpers per case, which reads worse and asserts
// nothing extra.
@MockitoSettings(strictness = Strictness.LENIENT)
class OnboardingServiceTest {

    private static final String EMAIL = "asha@example.test";

    @Mock
    private UserRepository userRepository;

    @Mock
    private CandidateProfileRepository candidateProfileRepository;

    private OnboardingService service;

    @BeforeEach
    void setUp() {
        service = new OnboardingService(userRepository, candidateProfileRepository);
    }

    private User user(Role role) {
        User user = new User();
        user.setEmail(EMAIL);
        user.setRole(role);
        return user;
    }

    private void givenUser(Role role) {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(role)));
    }

    private void givenProfile(CandidateProfile profile) {
        when(candidateProfileRepository.findByUserEmail(EMAIL))
                .thenReturn(Optional.of(profile));
        // Persisting is a no-op here: the entity is mutated in place, so the
        // assertions can read it back without a session.
        when(candidateProfileRepository.save(any(CandidateProfile.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private CandidateProfile emptyProfile() {
        CandidateProfile profile = new CandidateProfile();
        profile.setUser(user(Role.CANDIDATE));
        return profile;
    }

    @Nested
    @DisplayName("status")
    class Status {

        @Test
        @DisplayName("a recruiter is never sent to the wizard")
        void recruiterIsNotPending() {
            givenUser(Role.RECRUITER);
            when(candidateProfileRepository.findByUserEmail(EMAIL)).thenReturn(Optional.empty());

            OnboardingStatusResponse status = service.status(EMAIL);

            // The loop-guard: required=false AND completed=true, so isPending()
            // is false even if a future caller reads only one of them.
            assertThat(status.isRequired()).isFalse();
            assertThat(status.isCompleted()).isTrue();
            assertThat(status.isPending()).isFalse();
            assertThat(status.getRole()).isEqualTo("RECRUITER");
        }

        @Test
        @DisplayName("a candidate with no profile at all is pending, with every step false")
        void freshCandidateIsPending() {
            givenUser(Role.CANDIDATE);
            when(candidateProfileRepository.findByUserEmail(EMAIL)).thenReturn(Optional.empty());

            OnboardingStatusResponse status = service.status(EMAIL);

            assertThat(status.isPending()).isTrue();
            assertThat(status.isPersonal()).isFalse();
            assertThat(status.isSkills()).isFalse();
            assertThat(status.isResume()).isFalse();
            assertThat(status.isEducation()).isFalse();
            assertThat(status.isExperience()).isFalse();
            assertThat(status.getEducationEntries()).isEmpty();
        }

        @Test
        @DisplayName("a filled-in profile reports each step true")
        void filledProfileReportsSteps() {
            givenUser(Role.CANDIDATE);
            CandidateProfile profile = emptyProfile();
            profile.setFullName("Asha Patel");
            profile.setSkills("java, sql");
            profile.setResumeLink("https://example.test/cv.pdf");

            EducationRequest degree = new EducationRequest();
            degree.setDegree("B.E. Computer Science");
            degree.setInstitution("COEP");
            givenProfile(profile);
            service.saveEducation(EMAIL, List.of(degree));

            OnboardingStatusResponse status = service.status(EMAIL);

            assertThat(status.isPersonal()).isTrue();
            assertThat(status.isSkills()).isTrue();
            assertThat(status.isResume()).isTrue();
            assertThat(status.isEducation()).isTrue();
            assertThat(status.isExperience()).isFalse();
        }

        @Test
        @DisplayName("an uploaded file counts as a resume exactly like a hosted link")
        void uploadedFileCountsAsResume() {
            givenUser(Role.CANDIDATE);
            CandidateProfile profile = emptyProfile();
            profile.setResumeStoredName("4b1f.pdf");
            givenProfile(profile);

            assertThat(service.status(EMAIL).isResume()).isTrue();
        }

        @Test
        @DisplayName("skipping unblocks the dashboard but does not claim completion")
        void skipSettlesWithoutCompleting() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            OnboardingStatusResponse afterSkip = service.skip(EMAIL);

            assertThat(afterSkip.isSkipped()).isTrue();
            assertThat(afterSkip.isCompleted()).isFalse();
            assertThat(afterSkip.isPending()).isFalse();
        }
    }

    @Nested
    @DisplayName("completion")
    class Completion {

        @Test
        @DisplayName("skipping twice does not move the timestamp")
        void skipIsIdempotent() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            OnboardingStatusResponse first = service.skip(EMAIL);
            OnboardingStatusResponse second = service.skip(EMAIL);

            assertThat(first.getSkippedAt()).isEqualTo(second.getSkippedAt());
        }

        @Test
        @DisplayName("completing after a skip records both facts rather than erasing one")
        void completeAfterSkipKeepsHistory() {
            givenUser(Role.CANDIDATE);
            CandidateProfile profile = emptyProfile();
            givenProfile(profile);

            service.skip(EMAIL);
            OnboardingStatusResponse status = service.complete(EMAIL);

            // Both timestamps survive, and completion is what settles the
            // redirect: someone who finished on their second visit must not be
            // offered the wizard again.
            assertThat(status.isSkipped()).isTrue();
            assertThat(status.isCompleted()).isTrue();
            assertThat(status.isPending()).isFalse();
            assertThat(status.getSkippedAt()).isNotNull();
            assertThat(status.getCompletedAt()).isNotNull();
        }

        @Test
        @DisplayName("skipping after completing cannot un-complete the profile")
        void skipAfterCompleteDoesNotUndo() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            service.complete(EMAIL);
            OnboardingStatusResponse status = service.skip(EMAIL);

            assertThat(status.isCompleted()).isTrue();
            assertThat(status.isSkipped()).isFalse();
        }
    }

    @Nested
    @DisplayName("education")
    class Education {

        @Test
        @DisplayName("saving replaces the list rather than appending to it")
        void replacesWholeList() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            service.saveEducation(EMAIL, List.of(degree("B.E."), degree("M.Tech.")));
            List<com.example.smarthire.dto.response.EducationResponse> after =
                    service.saveEducation(EMAIL, List.of(degree("Ph.D.")));

            assertThat(after).hasSize(1);
            assertThat(after.get(0).getDegree()).isEqualTo("Ph.D.");
        }

        @Test
        @DisplayName("an entry cannot exceed the cap — that is a script, not a person")
        void rejectsTooManyEntries() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            List<EducationRequest> tooMany = java.util.stream.IntStream.range(0, 11)
                    .mapToObj(i -> degree("Degree " + i))
                    .toList();

            assertThatThrownBy(() -> service.saveEducation(EMAIL, tooMany))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("10");
        }

        private EducationRequest degree(String name) {
            EducationRequest request = new EducationRequest();
            request.setDegree(name);
            request.setInstitution("Some University");
            return request;
        }
    }

    @Nested
    @DisplayName("experience")
    class Experience {

        @Test
        @DisplayName("a current role never keeps an end date")
        void currentRoleHasNoEndDate() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            ExperienceRequest current = new ExperienceRequest();
            current.setTitle("SDE Intern");
            current.setCompany("Acme");
            current.setType(ExperienceType.INTERNSHIP);
            current.setStartDate(LocalDate.of(2024, 1, 1));
            current.setCurrent(true);

            List<com.example.smarthire.dto.response.ExperienceResponse> saved =
                    service.saveExperience(EMAIL, List.of(current));

            assertThat(saved.get(0).isCurrent()).isTrue();
            assertThat(saved.get(0).getEndDate()).isNull();
        }

        @Test
        @DisplayName("a past role keeps its end date")
        void pastRoleKeepsEndDate() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());

            ExperienceRequest past = new ExperienceRequest();
            past.setTitle("Analyst");
            past.setCompany("Globex");
            past.setType(ExperienceType.FULL_TIME);
            past.setStartDate(LocalDate.of(2021, 6, 1));
            past.setEndDate(LocalDate.of(2023, 5, 31));

            List<com.example.smarthire.dto.response.ExperienceResponse> saved =
                    service.saveExperience(EMAIL, List.of(past));

            assertThat(saved.get(0).isCurrent()).isFalse();
            assertThat(saved.get(0).getEndDate()).isEqualTo(LocalDate.of(2023, 5, 31));
        }

        @Test
        @DisplayName("emptying the list clears it — the wizard's 'remove all' works")
        void emptyListClearsEntries() {
            givenUser(Role.CANDIDATE);
            givenProfile(emptyProfile());
            service.saveExperience(EMAIL, List.of());

            assertThat(service.status(EMAIL).isExperience()).isFalse();
        }
    }

    /** Guards against a stray state leak between the two timestamps. */
    @Test
    @DisplayName("a profile with neither timestamp stays pending")
    void neverAskedStaysPending() {
        givenUser(Role.CANDIDATE);
        CandidateProfile profile = emptyProfile();
        profile.setOnboardingCompletedAt(null);
        profile.setOnboardingSkippedAt(null);
        givenProfile(profile);

        OnboardingStatusResponse status = service.status(EMAIL);

        assertThat(status.isCompleted()).isFalse();
        assertThat(status.isSkipped()).isFalse();
        assertThat(status.getCompletedAt()).isNull();
        assertThat(status.isPending()).isTrue();
    }

    /** Guards the timestamp semantics directly, not just through the flag. */
    @Test
    @DisplayName("completion is recorded with a timestamp")
    void completionTimestampIsSet() {
        givenUser(Role.CANDIDATE);
        givenProfile(emptyProfile());

        OnboardingStatusResponse status = service.complete(EMAIL);

        assertThat(status.getCompletedAt()).isNotNull();
        assertThat(status.getCompletedAt()).isBeforeOrEqualTo(LocalDateTime.now());
    }
}
