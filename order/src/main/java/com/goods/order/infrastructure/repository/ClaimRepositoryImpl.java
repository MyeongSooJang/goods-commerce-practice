package com.goods.order.infrastructure.repository;

import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.enumtype.ClaimStatus;
import com.goods.order.domain.enumtype.ClaimType;
import com.goods.order.domain.model.FailedPaymentRefund;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.goods.order.domain.repository.ClaimRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ClaimRepositoryImpl implements ClaimRepository {

    private final ClaimJpaRepository claimJpaRepository;

    @Override
    public List<Claim> saveAll(List<Claim> claims) {
        return claimJpaRepository.saveAll(claims);
    }

    @Override
    public List<Claim> findAllByRefundRequestId(UUID refundRequestId) {
        return claimJpaRepository.findAllByRefundRequestId(refundRequestId);
    }

    @Override
    public List<Claim> findAllByOrderId(UUID orderId) {
        return claimJpaRepository.findAllByOrderId(orderId);
    }

    @Override
    public List<Claim> findAllRefundProcessing(UUID refundRequestId) {
        return claimJpaRepository.findAllByRefundRequestIdAndStatus(refundRequestId, ClaimStatus.REFUND_PROCESSING);
    }

    @Override
    public List<UUID> findRefundRequestIdsProcessingBefore(LocalDateTime threshold) {
        return claimJpaRepository.findRefundRequestIdsByStatusAndUpdatedAtBefore(ClaimStatus.REFUND_PROCESSING, threshold);
    }

    @Override
    public Page<FailedPaymentRefund> findFailedPaymentRefunds(Pageable pageable) {
        return claimJpaRepository.findFailedPaymentRefunds(ClaimType.PAYMENT_REFUND, ClaimStatus.REJECTED, pageable);
    }
}
