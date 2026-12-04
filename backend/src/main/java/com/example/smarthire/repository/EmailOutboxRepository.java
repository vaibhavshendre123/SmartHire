package com.example.smarthire.repository;

import com.example.smarthire.entity.EmailOutbox;
import com.example.smarthire.enums.OutboxStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, Long> {

    /**
     * The oldest undelivered messages, for one relay tick.
     *
     * <p>Ordered oldest-first so a backlog drains in the order events
     * happened — a candidate waiting on an offer should not be behind a
     * message that arrived later. Bounded by {@link Pageable} so one tick
     * cannot load an unbounded queue into memory.</p>
     *
     * <p>{@code PENDING} only: SENT is terminal and FAILED is deliberately
     * not retried, which is what keeps a permanently undeliverable address
     * from being polled forever.</p>
     *
     * <p>Row lock: {@code SELECT ... FOR UPDATE} on the batch, so two relay
     * instances cannot claim the same message and send it twice. The lock
     * requires a transaction, which the relay tick provides.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EmailOutbox e WHERE e.status = :status ORDER BY e.createdAt ASC")
    List<EmailOutbox> findByStatusOldestFirst(OutboxStatus status, Pageable pageable);

    /** Counts by status — the health signal for the relay. */
    @Query("SELECT e.status, COUNT(e) FROM EmailOutbox e GROUP BY e.status")
    List<Object[]> countByStatus();
}
