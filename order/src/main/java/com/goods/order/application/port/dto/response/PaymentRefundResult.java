package com.goods.order.application.port.dto.response;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.RefundStatus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record PaymentRefundResult(
        UUID orderId,
        long totalRefundAmount,
        RefundStatus status,
        Instant processedAt
) {

    public static PaymentRefundResult createProcessing(UUID orderId) {
        return new PaymentRefundResult(orderId, 0L, RefundStatus.PROCESSING, Instant.now());
    }

    public static PaymentRefundResult createFailed(UUID orderId) {
        return new PaymentRefundResult(orderId, 0L, RefundStatus.FAILED, Instant.now());
    }

    public boolean isProcessing() {
        return status == RefundStatus.PROCESSING;
    }

    public boolean isSucceeded() {
        return status == RefundStatus.SUCCEEDED;
    }

    public boolean isFailed() {
        return status == RefundStatus.FAILED;
    }

    public void validateNotFailed() {
        if (isFailed()) {
            throw new CustomException(ErrorCode.REFUND_FAILED);
        }
    }

    public long calculateRefundedAmount() {
        return isSucceeded() ? totalRefundAmount : 0L;
    }

    public LocalDateTime findProcessedDateTime() {
        return LocalDateTime.ofInstant(processedAt, ZoneId.systemDefault());
    }
}
