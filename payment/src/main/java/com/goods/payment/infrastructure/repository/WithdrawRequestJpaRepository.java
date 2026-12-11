package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WithdrawRequestJpaRepository extends JpaRepository<WithdrawRequest, UUID> {

    Page<WithdrawRequest> findByMemberId(UUID memberId, Pageable pageable);

    boolean existsByMemberIdAndStatusIn(UUID memberId, Collection<WithdrawStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select withdrawRequest from WithdrawRequest withdrawRequest where withdrawRequest.withdrawRequestId = :withdrawRequestId")
    Optional<WithdrawRequest> findByIdForUpdate(@Param("withdrawRequestId") UUID withdrawRequestId);
}
