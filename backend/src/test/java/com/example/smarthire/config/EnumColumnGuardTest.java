package com.example.smarthire.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The schema guard that keeps a new enum constant from being rejected by a
 * stale MySQL {@code ENUM} column.
 *
 * <p>The predicate and the statement are the whole risk surface: widen
 * nothing and {@code PAUSED} 500s again, widen everything and the guard
 * rewrites columns it should leave alone. Both are pinned here; the JDBC
 * path itself is exercised against MySQL at startup.</p>
 */
class EnumColumnGuardTest {

    @Test
    @DisplayName("a native enum column is exactly what needs widening")
    void nativeEnumNeedsWidening() {
        assertThat(EnumColumnGuard.needsWidening("enum('DRAFT','PUBLISHED','CLOSED')")).isTrue();
        assertThat(EnumColumnGuard.needsWidening("ENUM('A','B')")).isTrue();
    }

    @Test
    @DisplayName("already-widened and non-enum columns are left alone")
    void otherTypesAreIgnored() {
        assertThat(EnumColumnGuard.needsWidening("varchar(64)")).isFalse();
        assertThat(EnumColumnGuard.needsWidening("char(1)")).isFalse();
        assertThat(EnumColumnGuard.needsWidening("int")).isFalse();
        assertThat(EnumColumnGuard.needsWidening(null)).isFalse();
    }

    @Test
    @DisplayName("the statement quotes identifiers and never changes the target type")
    void widenStatementShape() {
        EnumColumnGuard.Column jobsStatus = new EnumColumnGuard.Column("jobs", "status");

        assertThat(EnumColumnGuard.widenDdl(jobsStatus, true))
                .isEqualTo("ALTER TABLE `jobs` MODIFY `status` VARCHAR(64) NOT NULL");
    }

    @Test
    @DisplayName("nullability is preserved — MODIFY without NOT NULL would relax a required column")
    void nullabilityIsPreserved() {
        EnumColumnGuard.Column optional = new EnumColumnGuard.Column("jobs", "work_mode");

        assertThat(EnumColumnGuard.widenDdl(optional, false))
                .isEqualTo("ALTER TABLE `jobs` MODIFY `work_mode` VARCHAR(64)");
    }

    @Test
    @DisplayName("every enum-typed column this application writes is guarded")
    void allWrittenEnumColumnsAreCovered() {
        assertThat(EnumColumnGuard.ENUM_COLUMNS).contains(
                new EnumColumnGuard.Column("jobs", "status"),
                new EnumColumnGuard.Column("applications", "status"),
                new EnumColumnGuard.Column("users", "role"),
                new EnumColumnGuard.Column("jobs", "work_mode"),
                new EnumColumnGuard.Column("candidate_profiles", "preferred_work_mode"));
    }
}
