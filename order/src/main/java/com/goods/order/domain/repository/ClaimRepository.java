package com.goods.order.domain.repository;

import com.goods.order.domain.entity.Claim;

import com.goods.order.domain.model.FailedPaymentRefund;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ClaimRepository {

    List<Claim> saveAll(List<Claim> claims);

    List<Claim> findAllByRefundRequestId(UUID refundRequestId);

    List<Claim> findAllByOrderId(UUID orderId);

    List<Claim> findAllRefundProcessing(UUID refundRequestId);

    List<UUID> findRefundRequestIdsProcessingBefore(LocalDateTime threshold);

    Page<FailedPaymentRefund> findFailedPaymentRefunds(Pageable pageable);
}
