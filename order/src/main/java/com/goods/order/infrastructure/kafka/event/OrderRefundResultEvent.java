package com.goods.order.infrastructure.kafka.event;

import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.RefundStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderRefundResultEvent(
        UUID orderId,
        UUID orderCancelRequestId,
        BigDecimal totalRefundAmount,
        String status,
        Instant occurredAt
) {

    private static final String SUCCESS = "SUCCESS";
    private static final String FAILED = "FAILED";

    public OrderRefundResultEvent {
        if (orderId == null || orderCancelRequestId == null || totalRefundAmount == null || occurredAt == null) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE);
        }
        if (!SUCCESS.equals(status) && !FAILED.equals(status)) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    public PaymentRefundResult createRefundResult() {
        RefundStatus refundStatus = SUCCESS.equals(status) ? RefundStatus.SUCCEEDED : RefundStatus.FAILED;
        return new PaymentRefundResult(orderId, totalRefundAmount, refundStatus, occurredAt);
    }
}
