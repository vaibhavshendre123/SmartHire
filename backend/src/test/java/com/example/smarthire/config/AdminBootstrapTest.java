package com.example.smarthire.config;

import com.example.smarthire.entity.User;
import com.example.smarthire.enums.Role;
import com.example.smarthire.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Provisioning the administrator.
 *
 * <p>The behaviour worth pinning is what this does to an account that already
 * exists. A restart must never be able to reset an administrator's password —
 * that would turn every deploy into a credential rotation — while promoting a
 * mis-roled account is worth doing, because a platform that cannot review
 * companies is stuck.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminBootstrapTest {

    private static final String EMAIL = "root@smarthire.test";

    @Mock
    private UserRepository userRepository;

    @Mock
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(userRepository, passwordEncoder, email, password);
    }

    @Test
    @DisplayName("with no configuration, nothing is created and nothing is said")
    void unconfiguredDoesNothing() {
        bootstrap("", "").run(null);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("a password alone does not create an account")
    void passwordAloneDoesNothing() {
        bootstrap("", "secret").run(null);
        bootstrap(EMAIL, "").run(null);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("a configured but missing account is created as an administrator")
    void createsTheAccount() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(passwordEncoder.encode("s3cret")).thenReturn("$2a$encoded");

        bootstrap(EMAIL, "s3cret").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());

        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
        // The hash, never the plaintext: the account must be usable without
        // the credential being recoverable from the database.
        assertThat(saved.getValue().getPassword()).isEqualTo("$2a$encoded");
        assertThat(saved.getValue().getPassword()).isNotEqualTo("s3cret");
    }

    @Test
    @DisplayName("an existing administrator's password is left exactly as it was")
    void neverResetsAnExistingPassword() {
        User existing = new User();
        existing.setEmail(EMAIL);
        existing.setPassword("$2a$old-hash");
        existing.setRole(Role.ADMIN);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));

        bootstrap(EMAIL, "a-new-password").run(null);

        // The point of the test: a restart must not be able to rotate a
        // credential, or every deploy becomes a password change.
        verify(userRepository, never()).save(any(User.class));
        assertThat(existing.getPassword()).isEqualTo("$2a$old-hash");
    }

    @Test
    @DisplayName("a mis-roled account is promoted so review is actually possible")
    void promotesTheWrongRole() {
        User existing = new User();
        existing.setEmail(EMAIL);
        existing.setPassword("$2a$old-hash");
        existing.setRole(Role.RECRUITER);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));

        bootstrap(EMAIL, "s3cret").run(null);

        verify(userRepository).save(existing);
        assertThat(existing.getRole()).isEqualTo(Role.ADMIN);
        // Still no password change while promoting.
        assertThat(existing.getPassword()).isEqualTo("$2a$old-hash");
    }

    @Test
    @DisplayName("the email is normalised so two spellings cannot make two accounts")
    void normalisesTheEmail() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        bootstrap("  ROOT@Smarthire.TEST  ", "s3cret").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
    }
}
