package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record PaymentRefundResult(
        UUID refundId,
        UUID orderId,
        UUID orderCancelRequestId,
        PaymentRefundStatus refundStatus,
        PaymentRefundType refundType,
        long totalRefundAmount,
        List<PaymentRefundItemResult> itemResults,
        LocalDateTime processedAt
) {

    public boolean isProcessing() {
        return refundStatus == PaymentRefundStatus.PROCESSING;
    }

    public boolean isSucceeded() {
        return refundStatus == PaymentRefundStatus.SUCCEEDED;
    }
}
