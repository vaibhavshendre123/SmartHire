package com.example.smarthire.config;

import com.example.smarthire.service.RefreshTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Sweeps expired refresh-token rows once at startup.
 *
 * <p>An expired refresh token cannot be used, so past the retention window it
 * is pure cost — a row nobody can act on. Sweeping on startup is enough at
 * this scale, and it is deliberately not {@code @Scheduled} even though
 * scheduling is now enabled for the email outbox relay: a timer would fire in
 * <i>every</i> instance, so each one would run the same delete against rows
 * they can all already see. A single sweep per boot is the smaller thing that
 * actually does the job.</p>
 *
 * <p>The sweep runs <b>after</b> Flyway, because an {@link ApplicationRunner}
 * executes once the context is fully started — so on the first boot after the
 * migration that creates the table, the table exists by the time this runs.</p>
 *
 * <p>Failures are logged and swallowed. A purge that cannot run must not stop
 * the application from starting: the table would keep growing, which is a
 * problem, but refusing to serve requests because cleanup failed is a worse
 * one.</p>
 */
@Component
public class RefreshTokenSweeper implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenSweeper.class);

    private final RefreshTokenService refreshTokenService;

    public RefreshTokenSweeper(RefreshTokenService refreshTokenService) {
        this.refreshTokenService = refreshTokenService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int purged = refreshTokenService.purgeExpired();
            if (purged > 0) {
                log.info("Purged {} expired refresh token(s)", purged);
            } else {
                log.debug("No expired refresh tokens to purge");
            }
        } catch (RuntimeException ex) {
            log.warn("Could not purge expired refresh tokens: {}", ex.getMessage());
        }
    }
}
