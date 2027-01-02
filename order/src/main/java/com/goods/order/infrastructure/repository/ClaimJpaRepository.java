package com.goods.order.infrastructure.repository;

import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.enumtype.ClaimStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ClaimJpaRepository extends JpaRepository<Claim, UUID> {

    @Query("""
        select c from Claim c
        join fetch c.orderItem i
        join fetch i.order
        where c.refundRequestId = :refundRequestId
        """)
    List<Claim> findAllByRefundRequestId(@Param("refundRequestId") UUID refundRequestId);

    @Query("select c from Claim c where c.orderItem.order.orderId = :orderId")
    List<Claim> findAllByOrderId(@Param("orderId") UUID orderId);

    List<Claim> findAllByRefundRequestIdAndStatus(UUID refundRequestId, ClaimStatus status);

    @Query("""
        select distinct c.refundRequestId from Claim c
        where c.status = :status
          and c.updatedAt < :threshold
        """)
    List<UUID> findRefundRequestIdsByStatusAndUpdatedAtBefore(
            @Param("status") ClaimStatus status,
            @Param("threshold") LocalDateTime threshold
    );
}
