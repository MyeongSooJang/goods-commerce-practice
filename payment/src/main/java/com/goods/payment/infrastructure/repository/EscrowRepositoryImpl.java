package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.repository.EscrowRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
/**
 * EscrowRepository 포트를 Spring Data JPA로 연결하는 adapter다.
 * 다중 seller 주문 시나리오에 맞춰 목록 저장과 seller 기준 조회를 노출한다.
 */
public class EscrowRepositoryImpl implements EscrowRepository {

    private static final List<EscrowStatus> PENDING_STATUSES = List.of(EscrowStatus.HELD, EscrowStatus.PROCESSING);

    private final EscrowJpaRepository escrowJpaRepository;

    public EscrowRepositoryImpl(EscrowJpaRepository escrowJpaRepository) {
        this.escrowJpaRepository = escrowJpaRepository;
    }

    @Override
    public Escrow save(Escrow escrow) {
        return escrowJpaRepository.save(escrow);
    }

    @Override
    public List<Escrow> saveAll(List<Escrow> escrows) {
        return escrowJpaRepository.saveAll(escrows);
    }

    @Override
    public Optional<Escrow> findById(UUID escrowId) {
        return escrowJpaRepository.findById(escrowId);
    }

    @Override
    public List<Escrow> findAllByOrderIdAndSellerMemberId(UUID orderId, UUID sellerMemberId) {
        return escrowJpaRepository.findAllByOrderIdAndSellerMemberId(orderId, sellerMemberId);
    }

    @Override
    public List<Escrow> findAllByOrderIdAndSellerMemberIdForUpdate(UUID orderId, UUID sellerMemberId) {
        return escrowJpaRepository.findWithLockByOrderIdAndSellerMemberId(orderId, sellerMemberId);
    }

    @Override
    public List<Escrow> findAllByOrderId(UUID orderId) {
        return escrowJpaRepository.findAllByOrderId(orderId);
    }

    @Override
    public List<Escrow> lockAllByOrderId(UUID orderId) {
        return escrowJpaRepository.findWithLockByOrderId(orderId);
    }

    @Override
    public boolean existsByOrderId(UUID orderId) {
        return escrowJpaRepository.existsByOrderId(orderId);
    }

    @Override
    public List<Escrow> findAllByOrderItemIdIn(List<UUID> orderItemIds) {
        return escrowJpaRepository.findAllByOrderItemIdIn(orderItemIds);
    }

    @Override
    public Page<Escrow> findPendingBySellerMemberId(UUID sellerMemberId, Pageable pageable) {
        return escrowJpaRepository.findBySellerMemberIdAndEscrowStatusIn(sellerMemberId, PENDING_STATUSES, pageable);
    }

    @Override
    public boolean existsPendingBySellerMemberId(UUID sellerMemberId) {
        return escrowJpaRepository.existsBySellerMemberIdAndEscrowStatusIn(sellerMemberId, PENDING_STATUSES);
    }
}
