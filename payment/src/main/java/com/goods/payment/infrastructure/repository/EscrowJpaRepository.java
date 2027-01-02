package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.EscrowStatus;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

/**
 * escrow JPA 저장소다.
 * 다중 seller 주문 이후 orderId 전체 조회와 orderId + seller 단건 조회를 모두 지원한다.
 */
public interface EscrowJpaRepository extends JpaRepository<Escrow, UUID> {

    List<Escrow> findAllByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Escrow> findWithLockByOrderId(UUID orderId);

    List<Escrow> findAllByOrderIdAndSellerMemberId(UUID orderId, UUID sellerMemberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Escrow> findWithLockByOrderIdAndSellerMemberId(UUID orderId, UUID sellerMemberId);

    List<Escrow> findAllByOrderItemIdIn(List<UUID> orderItemIds);

    Page<Escrow> findBySellerMemberIdAndEscrowStatusIn(UUID sellerMemberId, Collection<EscrowStatus> escrowStatuses, Pageable pageable);

    boolean existsBySellerMemberIdAndEscrowStatusIn(UUID sellerMemberId, Collection<EscrowStatus> escrowStatuses);
}
