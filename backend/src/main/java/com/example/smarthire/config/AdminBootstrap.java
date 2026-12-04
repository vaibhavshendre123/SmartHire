package com.example.smarthire.config;

import com.example.smarthire.entity.User;
import com.example.smarthire.enums.Role;
import com.example.smarthire.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator from the environment.
 *
 * <h2>Why an environment variable and not a registration option</h2>
 *
 * <p>Registration rejects {@code ADMIN} — it always has, and rightly so: a
 * sign-up form that offers "make me an administrator" is a privilege
 * escalation with extra steps. That leaves the platform without an
 * administrator at all, which matters now that companies can be reviewed and
 * verified by a human, because there is nobody to do it.</p>
 *
 * <p>So the account is provisioned by whoever is running the deployment,
 * with credentials that exist only in that environment's configuration. The
 * password is never written to a repository, a seed file, or a test fixture —
 * the one thing that must not be checked in is the one thing that is not.</p>
 *
 * <h2>What it will and will not do to an existing account</h2>
 *
 * <ul>
 *   <li>Missing account — created with the configured password.</li>
 *   <li>Existing account — <b>not</b> touched: no password reset, no email
 *       change. An operator who wants to rotate the credential does so
 *       deliberately, not as a side effect of a restart.</li>
 *   <li>Existing account with another role — promoted to ADMIN, and logged.
 *       A half-configured deployment where the intended administrator cannot
 *       review anything is worse than a surprising log line, and the log line
 *       says exactly what changed.</li>
 * </ul>
 *
 * <p>With neither variable set — the normal state for local development and
 * for every candidate — this does nothing at all.</p>
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.admin.email:}") String email,
                          @Value("${app.admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            // Not configured: normal for local development. Saying nothing is
            // right — a log line here would read like a problem to fix.
            return;
        }

        String normalized = email.trim().toLowerCase();
        User existing = userRepository.findByEmail(normalized).orElse(null);

        if (existing == null) {
            User admin = new User();
            admin.setEmail(normalized);
            admin.setPassword(passwordEncoder.encode(password));
            admin.setRole(Role.ADMIN);
            userRepository.save(admin);
            log.info("Created administrator account {}", normalized);
            return;
        }

        if (existing.getRole() != Role.ADMIN) {
            log.warn("Promoting {} from {} to ADMIN as configured by app.admin.email",
                    normalized, existing.getRole());
            existing.setRole(Role.ADMIN);
            userRepository.save(existing);
        }
        // An existing administrator's password is left exactly as it is.
    }
}
