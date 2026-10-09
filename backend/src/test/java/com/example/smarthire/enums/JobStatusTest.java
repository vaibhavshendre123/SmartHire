package com.example.smarthire.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The job lifecycle as declared in {@link JobStatus}.
 *
 * <p>Previously the status column accepted any value from any value, so a
 * closed posting could be resurrected by a PATCH and a draft could jump
 * straight to CLOSED without ever being public. These assertions pin the
 * graph: publish, pause, close, unpublish, reopen — and nothing else.</p>
 */
class JobStatusTest {

    @Test
    @DisplayName("a draft can be published or cancelled, never paused")
    void draftTransitions() {
        assertThat(JobStatus.DRAFT.canTransitionTo(JobStatus.PUBLISHED)).isTrue();
        assertThat(JobStatus.DRAFT.canTransitionTo(JobStatus.CLOSED)).isTrue();
        assertThat(JobStatus.DRAFT.canTransitionTo(JobStatus.PAUSED)).isFalse();
    }

    @Test
    @DisplayName("a published job can be paused, closed or taken back to draft")
    void publishedTransitions() {
        assertThat(JobStatus.PUBLISHED.canTransitionTo(JobStatus.PAUSED)).isTrue();
        assertThat(JobStatus.PUBLISHED.canTransitionTo(JobStatus.CLOSED)).isTrue();
        assertThat(JobStatus.PUBLISHED.canTransitionTo(JobStatus.DRAFT)).isTrue();
    }

    @Test
    @DisplayName("a paused job can resume or be closed")
    void pausedTransitions() {
        assertThat(JobStatus.PAUSED.canTransitionTo(JobStatus.PUBLISHED)).isTrue();
        assertThat(JobStatus.PAUSED.canTransitionTo(JobStatus.CLOSED)).isTrue();
        assertThat(JobStatus.PAUSED.canTransitionTo(JobStatus.DRAFT)).isFalse();
    }

    @Test
    @DisplayName("a closed job can be reopened, but only to draft or published")
    void closedTransitions() {
        assertThat(JobStatus.CLOSED.canTransitionTo(JobStatus.PUBLISHED)).isTrue();
        assertThat(JobStatus.CLOSED.canTransitionTo(JobStatus.DRAFT)).isTrue();
        assertThat(JobStatus.CLOSED.canTransitionTo(JobStatus.PAUSED)).isFalse();
    }

    @Test
    @DisplayName("re-submitting the current status is a no-op, not an error")
    void selfTransitionIsAllowed() {
        for (JobStatus status : JobStatus.values()) {
            assertThat(status.canTransitionTo(status)).isTrue();
        }
    }

    @Test
    @DisplayName("a null target is rejected rather than throwing")
    void nullTargetRejected() {
        assertThat(JobStatus.PUBLISHED.canTransitionTo(null)).isFalse();
    }

    @Test
    @DisplayName("only PUBLISHED takes applications")
    void onlyPublishedAcceptsApplications() {
        assertThat(JobStatus.PUBLISHED.acceptsApplications()).isTrue();
        assertThat(JobStatus.DRAFT.acceptsApplications()).isFalse();
        assertThat(JobStatus.PAUSED.acceptsApplications()).isFalse();
        assertThat(JobStatus.CLOSED.acceptsApplications()).isFalse();
    }
}
