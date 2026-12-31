package com.goods.payment.domain.repository;

import com.goods.payment.domain.entity.Charge;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ChargeRepository {

    Optional<Charge> findById(UUID chargeId);

    Optional<Charge> findByIdForUpdate(UUID chargeId);

    Optional<Charge> findByPgOrderIdForUpdate(String pgOrderId);

    Optional<Charge> findByIdAndMemberId(UUID chargeId, UUID memberId);

    Page<Charge> findByMemberId(UUID memberId, Pageable pageable);

    List<UUID> findIdsAwaitingConfirmationResultRequestedBefore(LocalDateTime requestedBefore);

    Charge save(Charge charge);
}
