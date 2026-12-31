package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.repository.ChargeRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
/**
 * ChargeRepository 포트를 Spring Data JPA로 연결하는 adapter다.
 */
public class ChargeRepositoryImpl implements ChargeRepository {

    private final ChargeJpaRepository chargeJpaRepository;

    public ChargeRepositoryImpl(ChargeJpaRepository chargeJpaRepository) {
        this.chargeJpaRepository = chargeJpaRepository;
    }

    @Override
    public Optional<Charge> findById(UUID chargeId) {
        return chargeJpaRepository.findById(chargeId);
    }

    @Override
    public Optional<Charge> findByIdForUpdate(UUID chargeId) {
        return chargeJpaRepository.findByIdForUpdate(chargeId);
    }

    @Override
    public Optional<Charge> findByPgOrderIdForUpdate(String pgOrderId) {
        return chargeJpaRepository.findByPgOrderIdForUpdate(pgOrderId);
    }

    @Override
    public Optional<Charge> findByIdAndMemberId(UUID chargeId, UUID memberId) {
        return chargeJpaRepository.findByIdAndMemberId(chargeId, memberId);
    }

    @Override
    public Page<Charge> findByMemberId(UUID memberId, Pageable pageable) {
        return chargeJpaRepository.findByMemberId(memberId, pageable);
    }

    @Override
    public List<UUID> findIdsAwaitingConfirmationResultRequestedBefore(LocalDateTime requestedBefore) {
        return chargeJpaRepository.findIdsAwaitingConfirmationResultRequestedBefore(requestedBefore);
    }

    @Override
    public Charge save(Charge charge) {
        return chargeJpaRepository.save(charge);
    }
}
