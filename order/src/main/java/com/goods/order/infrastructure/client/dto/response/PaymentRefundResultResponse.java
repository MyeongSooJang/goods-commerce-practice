package com.goods.order.infrastructure.client.dto.response;

import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.domain.enumtype.RefundStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record PaymentRefundResultResponse(
        UUID orderId,
        BigDecimal totalRefundAmount,
        String refundStatus,
        LocalDateTime processedAt
) {

    public PaymentRefundResult createRefundResult() {
        return new PaymentRefundResult(
                orderId,
                totalRefundAmount,
                RefundStatus.valueOf(refundStatus),
                processedAt.atZone(ZoneId.systemDefault()).toInstant()
        );
    }
}
