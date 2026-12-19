package com.edu.exam.outbox.repository;

import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository cho {@link OutboxEvent} sử dụng {@code FOR UPDATE SKIP LOCKED} an toàn khi chạy đa instance.
 */
public interface OutboxEventRepository
        extends JpaRepository<OutboxEvent, UUID>, JpaSpecificationExecutor<OutboxEvent> {

    @Query(
            value = """
                    SELECT * FROM outbox_events
                    WHERE status = 'PENDING'
                      AND next_retry_at <= :now
                    ORDER BY next_retry_at ASC, created_at ASC
                    LIMIT :batchSize
                    FOR UPDATE SKIP LOCKED
                    """,
            nativeQuery = true
    )
    List<OutboxEvent> findDuePendingForUpdate(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    @Query(
            value = """
                    SELECT * FROM outbox_events
                    WHERE status = 'PROCESSING'
                      AND locked_at < :cutoff
                    ORDER BY locked_at ASC
                    LIMIT :batchSize
                    FOR UPDATE SKIP LOCKED
                    """,
            nativeQuery = true
    )
    List<OutboxEvent> findStaleProcessingForUpdate(
            @Param("cutoff") Instant cutoff,
            @Param("batchSize") int batchSize
    );

    List<OutboxEvent> findByStatusAndLockedAtBefore(OutboxEventStatus status, Instant cutoff);

    long countByStatus(OutboxEventStatus status);

    @Modifying
    @Query("DELETE FROM OutboxEvent e WHERE e.status = :status AND e.processedAt < :cutoff")
    int deleteByStatusAndProcessedAtBefore(
            @Param("status") OutboxEventStatus status,
            @Param("cutoff") Instant cutoff
    );
}
