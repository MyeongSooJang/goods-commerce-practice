package com.goods.order.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record OrderCancelResult(
        UUID orderId,
        BigDecimal refundedAmount,
        int canceledItemCount,
        int returnRequestedItemCount,
        LocalDateTime processedAt
) {
}
