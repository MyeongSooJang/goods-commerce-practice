package com.goods.order.application.dto;

import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.ReturnRequestStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record ReturnInspectResult(
        UUID returnRequestId,
        ReturnRequestStatus status,
        InspectionResult inspectionResult,
        BigDecimal refundedAmount,
        LocalDateTime processedAt
) {

    public static ReturnInspectResult create(UUID returnRequestId, PaymentRefundResult refundResult) {
        ReturnRequestStatus status = refundResult.isSucceeded()
                ? ReturnRequestStatus.COMPLETED
                : ReturnRequestStatus.REFUND_PROCESSING;
        return new ReturnInspectResult(
                returnRequestId,
                status,
                InspectionResult.PASS,
                refundResult.calculateRefundedAmount(),
                refundResult.findProcessedDateTime()
        );
    }

    public static ReturnInspectResult create(ReturnRequest returnRequest, LocalDateTime processedAt) {
        return new ReturnInspectResult(
                returnRequest.getReturnRequestId(),
                returnRequest.getStatus(),
                returnRequest.getInspectionResult(),
                BigDecimal.ZERO,
                processedAt
        );
    }
}
