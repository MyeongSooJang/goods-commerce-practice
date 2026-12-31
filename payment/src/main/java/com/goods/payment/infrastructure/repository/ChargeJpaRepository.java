package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.Charge;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChargeJpaRepository extends JpaRepository<Charge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select charge from Charge charge where charge.id = :chargeId")
    Optional<Charge> findByIdForUpdate(@Param("chargeId") UUID chargeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select charge from Charge charge where charge.pgOrderId = :pgOrderId")
    Optional<Charge> findByPgOrderIdForUpdate(@Param("pgOrderId") String pgOrderId);

    @Query("""
            select charge.id from Charge charge
            where charge.chargeStatus = com.goods.payment.domain.enumtype.ChargeStatus.PENDING
              and charge.pgPaymentKey is not null
              and charge.requestedAt < :requestedBefore
            """)
    List<UUID> findIdsAwaitingConfirmationResultRequestedBefore(@Param("requestedBefore") LocalDateTime requestedBefore);

    Optional<Charge> findByIdAndMemberId(UUID chargeId, UUID memberId);

    Page<Charge> findByMemberId(UUID memberId, Pageable pageable);
}
