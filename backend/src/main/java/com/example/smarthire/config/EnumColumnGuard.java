package com.example.smarthire.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Turns MySQL {@code ENUM(...)} columns back into {@code VARCHAR} so that
 * adding a constant to a Java enum can never be blocked by stale DDL again.
 *
 * <h2>Why this exists</h2>
 *
 * <p>Hibernate maps {@code @Enumerated(EnumType.STRING)} to a native MySQL
 * {@code ENUM} column when it creates a table, and {@code ddl-auto=update} does not
 * reliably keep an existing column in step with a Java enum that has grown — in this
 * project the live {@code jobs.status} still declared the original three values after
 * {@link com.example.smarthire.enums.JobStatus} gained {@code PAUSED}, so
 * {@code PATCH /jobs/{id}/status?status=PAUSED} failed with
 * <i>Data truncated for column 'status'</i> — a 500 that unit tests cannot see, because
 * none of them open MySQL.</p>
 *
 * <p>That failure mode is silent until production and recurs with every future
 * status, role or work-mode value. This guard runs at <b>every</b> startup — it has
 * to, because Hibernate's {@code update} can retype the column back to a native
 * enum on some boots — checks the declared columns in {@code information_schema},
 * and widens only the ones that are still native enums. Each run is idempotent:
 * columns that are already {@code VARCHAR} are skipped without a write, so the cost
 * is a handful of cheap metadata queries per boot.</p>
 *
 * <p><b>Scope:</b> exactly the enum-typed columns this application writes. It
 * deliberately does not create, drop or reshape anything else — that is a
 * migration tool's job, and there is none in this project yet (see the
 * "Remaining gaps" note on Flyway).</p>
 */
@Component
public class EnumColumnGuard implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EnumColumnGuard.class);

    /** Every column Hibernate has created as a native enum in this schema. */
    static final List<Column> ENUM_COLUMNS = List.of(
            new Column("jobs", "status"),
            new Column("applications", "status"),
            new Column("users", "role"),
            new Column("jobs", "work_mode"),
            new Column("candidate_profiles", "preferred_work_mode"));

    /** Wide enough for any constant a Java enum is likely to grow. */
    static final String TARGET_TYPE = "VARCHAR(64)";

    private final DataSource dataSource;
    private final boolean enabled;

    public EnumColumnGuard(DataSource dataSource,
                           @Value("${schema.enum-widening.enabled:true}") boolean enabled) {
        this.dataSource = dataSource;
        this.enabled = enabled;
    }

    record Column(String table, String column) {
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            log.debug("Enum column widening is disabled (schema.enum-widening.enabled=false)");
            return;
        }

        int widened = 0;
        try (Connection connection = dataSource.getConnection()) {
            for (Column target : ENUM_COLUMNS) {
                String columnType = columnType(connection, target);
                if (columnType == null) {
                    // Table not created yet (fresh schema, first boot): the DDL
                    // Hibernate is about to run already contains every current
                    // constant, so there is nothing stale to widen.
                    continue;
                }
                if (!needsWidening(columnType)) {
                    continue;
                }
                String ddl = widenDdl(target, isNotNull(connection, target));
                try (Statement statement = connection.createStatement()) {
                    statement.execute(ddl);
                    widened++;
                    log.info("schema: {}.{} widened from {} to {}", target.table(), target.column(),
                            columnType, TARGET_TYPE);
                }
            }
        } catch (SQLException e) {
            log.error("schema: could not widen enum columns — a value outside the stored ENUM list " +
                            "will fail with 'Data truncated'. Manual fix: {}  ({})",
                    ENUM_COLUMNS.stream()
                            .map(c -> widenDdl(c, true))
                            .reduce((a, b) -> a + " " + b)
                            .orElse(""),
                    e.getMessage());
        }

        if (widened == 0) {
            log.debug("schema: enum columns already widened, nothing to do");
        }
    }

    /** Reads the declared type, or {@code null} when the column does not exist. */
    private String columnType(Connection connection, Column target) throws SQLException {
        return query(connection, target,
                "SELECT column_type FROM information_schema.columns " +
                        "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                rs -> rs.getString(1));
    }

    private boolean isNotNull(Connection connection, Column target) throws SQLException {
        Boolean notNull = query(connection, target,
                "SELECT is_nullable FROM information_schema.columns " +
                        "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                rs -> "NO".equalsIgnoreCase(rs.getString(1)));
        return Boolean.TRUE.equals(notNull);
    }

    private <T> T query(Connection connection, Column target, String sql, RowMapper<T> mapper)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, target.table());
            statement.setString(2, target.column());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? mapper.map(rs) : null;
            }
        }
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    /**
     * Only native enums need rewriting. {@code varchar}, {@code char} and
     * anything else already stores arbitrary strings.
     */
    static boolean needsWidening(String columnType) {
        return columnType != null && columnType.toLowerCase().startsWith("enum(");
    }

    /**
     * The exact statement to run. Nullability is copied from the existing
     * column — {@code MODIFY} without {@code NOT NULL} would silently make a
     * required column optional.
     */
    static String widenDdl(Column target, boolean notNull) {
        return "ALTER TABLE `" + target.table() + "` MODIFY `" + target.column() + "` "
                + TARGET_TYPE + (notNull ? " NOT NULL" : "");
    }
}
