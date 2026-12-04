package com.example.smarthire;

import org.junit.jupiter.api.Test;

/**
 * Boots the full application context against a throwaway MySQL.
 *
 * <p>See {@link MySqlTestSupport} for why this is a container now rather than
 * a {@code @EnabledIf} guard keyed off a gitignored secrets file. The short
 * version: it used to skip on a fresh clone, which meant the one test capable
 * of catching a broken context, a bad migration or entity/schema drift was
 * also the one test that usually did not run.</p>
 *
 * <p>This is the highest-value test in the build precisely because it is the
 * least mocking: real Flyway migrations, real Hibernate validation, real
 * security filter chain, real datasource. If the application can start in
 * here, it can start in production.</p>
 */
class SmarthireApplicationTests extends MySqlTestSupport {

    @Test
    void contextLoadsWithRealMigrations() {
        // Reaching this line means the context came up, which means Flyway
        // applied V1 and V2 to an empty database and Hibernate's
        // ddl-auto=validate accepted the resulting schema. Both of those
        // used to be checked only against a long-lived local database that
        // had been hand-patched over time.
    }
}
