package com.goods.order.infrastructure.repository;

import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.ReturnRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReturnRequestJpaRepository extends JpaRepository<ReturnRequest, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReturnRequest r where r.returnRequestId = :returnRequestId")
    Optional<ReturnRequest> findByIdForUpdate(@Param("returnRequestId") UUID returnRequestId);

    List<ReturnRequest> findAllByClaimIn(List<Claim> claims);

    boolean existsByOrderItem_OrderItemIdAndStatusNotIn(UUID orderItemId, List<ReturnRequestStatus> statuses);

    List<ReturnRequest> findByStatusAndPickedUpAtBefore(ReturnRequestStatus status, LocalDateTime threshold);

    Page<ReturnRequest> findBySellerIdAndStatus(UUID sellerId, ReturnRequestStatus status, Pageable pageable);
}
