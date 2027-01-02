package com.goods.order.domain.repository;

import com.goods.order.domain.entity.Claim;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ClaimRepository {

    List<Claim> saveAll(List<Claim> claims);

    List<Claim> findAllByRefundRequestId(UUID refundRequestId);

    List<Claim> findAllByOrderId(UUID orderId);

    List<Claim> findAllRefundProcessing(UUID refundRequestId);

    List<UUID> findRefundRequestIdsProcessingBefore(LocalDateTime threshold);
}
