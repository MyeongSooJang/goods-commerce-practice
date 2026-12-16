package com.goods.member.infrastructure.persistence;

import com.goods.member.domain.entity.OutboxEvent;
import com.goods.member.domain.enumtype.OutboxStatus;
import com.goods.member.domain.repository.OutboxRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface OutboxJpaRepository extends JpaRepository<OutboxEvent, UUID>, OutboxRepository {

    List<OutboxEvent> findTop100ByStatusOrderByCreatedAtAsc(OutboxStatus status);

    @Override
    default List<OutboxEvent> findByStatus(OutboxStatus status) {
        return findTop100ByStatusOrderByCreatedAtAsc(status);
    }

    @Override
    @Modifying
    @Query("""
            UPDATE OutboxEvent e
            SET e.status = 'PROCESSING',
                e.processingStartedAt = CURRENT_TIMESTAMP
            WHERE e.id = :id AND e.status = 'PENDING'
            """)
    int changeToProcessingIfPending(UUID id);

    @Override
    @Modifying
    @Query("""
            UPDATE OutboxEvent e
            SET e.status = 'PUBLISHED',
                e.publishedAt = CURRENT_TIMESTAMP,
                e.lastErrorMessage = null
            WHERE e.id = :id AND e.status = 'PROCESSING'
            """)
    int changeToPublishedIfProcessing(UUID id);

    @Override
    @Modifying
    @Query("""
            UPDATE OutboxEvent e
            SET e.status = 'PENDING'
            WHERE e.status = 'PROCESSING'
              AND COALESCE(e.processingStartedAt, e.createdAt) < :threshold
            """)
    int revertStuckProcessingToPending(LocalDateTime threshold);
}
