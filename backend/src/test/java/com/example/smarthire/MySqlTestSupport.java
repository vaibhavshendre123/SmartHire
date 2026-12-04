package com.example.smarthire;

import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Boots the application against a real MySQL, started fresh for this test run.
 *
 * <h2>Why a container and not a local database</h2>
 *
 * <p>This test used to be the weakest test in the suite. It carried
 * {@code @EnabledIf("...#databaseConfigured")}, which checked whether the
 * gitignored {@code application-local.properties} existed — so on a fresh
 * clone, in CI, or on any colleague's machine it reported {@code Skipped: 1}
 * and verified nothing at all. A test that cannot fail is not a test; it is a
 * green tick that happens to be a lie.</p>
 *
 * <p>Worse, it silently encoded "this only runs on the original author's
 * laptop" into the build. Replacing the guard with Testcontainers inverts the
 * default: the database is part of the test, so the context boots everywhere
 * with zero local configuration, and the only way to get a skip is to have no
 * Docker daemon at all — which is a genuine environmental limit rather than a
 * missing secrets file.</p>
 *
 * <h2>What the container gives us</h2>
 *
 * <ul>
 *   <li><b>Hermetic.</b> The schema comes from Flyway against an empty MySQL,
 *       exactly as it would on a first deployment, so the migrations are
 *       exercised on every run rather than assumed to still work.</li>
 *   <li><b>Isolated.</b> Each run gets a throwaway database on an ephemeral
 *       port. No shared state, no order dependence, no "works on my machine
 *       that already has the table".</li>
 *   <li><b>Honest.</b> {@code ddl-auto=validate} now actually runs against
 *       MySQL 8, so entity/migration drift fails here instead of in
 *       production.</li>
 * </ul>
 *
 * <h2>The one remaining skip</h2>
 *
 * <p>{@code @Testcontainers(disabledWithoutDocker = true)} keeps a hard
 * requirement on a Docker daemon from turning a contributor's no-Docker box
 * into a red build they cannot fix. The skip is JUnit-visible
 * ({@code DisabledWithoutDockerCondition}) and states its reason, so it can
 * never be mistaken for a pass. This is the only environment-dependent
 * behaviour left in the suite.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
abstract class MySqlTestSupport {

    /**
     * MySQL 8, matching production and the CI service container.
     *
     * <p>{@code @ServiceConnection} is what makes the wiring disappear:
     * Testcontainers reports the container's runtime port and credentials, and
     * Spring Boot replaces {@code spring.datasource.*} with them. Nothing
     * anywhere hard-codes port 3306, so two test classes can run in parallel
     * without colliding.</p>
     *
     * <p>{@code createDatabaseIfNotExist} and the SSL flags mirror the JDBC
     * URL in {@code application.properties} — a container starts with an empty
     * server, and the driver would otherwise try to negotiate TLS against a
     * local socket that does not need it.</p>
     */
    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("smarthire_test")
            .withCommand("--default-time-zone=UTC");
}
