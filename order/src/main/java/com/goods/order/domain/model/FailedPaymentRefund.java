package com.goods.order.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

public record FailedPaymentRefund(
        UUID orderId,
        UUID buyerId,
        UUID auctionId,
        long refundAmount,
        LocalDateTime failedAt
) {
}
