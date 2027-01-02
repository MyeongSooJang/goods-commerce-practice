package com.goods.order.application.dto;

import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.domain.enumtype.RefundStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** refundStatus는 취소한 항목이 없으면 null이고, PROCESSING이면 환불 결과를 기다리는 중이다. */
public record OrderCancelResult(
        UUID orderId,
        long refundedAmount,
        RefundStatus refundStatus,
        int canceledItemCount,
        int returnRequestedItemCount,
        LocalDateTime processedAt
) {

    public static OrderCancelResult create(UUID orderId, int returnRequestedItemCount) {
        return new OrderCancelResult(orderId, 0L, null, 0, returnRequestedItemCount, LocalDateTime.now());
    }

    public static OrderCancelResult create(
            PaymentRefundResult refundResult,
            int cancelRequestedItemCount,
            int returnRequestedItemCount
    ) {
        return new OrderCancelResult(
                refundResult.orderId(),
                refundResult.calculateRefundedAmount(),
                refundResult.status(),
                refundResult.isFailed() ? 0 : cancelRequestedItemCount,
                returnRequestedItemCount,
                refundResult.findProcessedDateTime()
        );
    }
}
