package com.goods.order.infrastructure.client.dto.request;

import com.goods.order.application.port.dto.request.PaymentRefundLineRequest;

import java.util.UUID;

public record ExternalPaymentRefundLineRequest(
        UUID orderItemId,
        long refundAmount
) {
    public static ExternalPaymentRefundLineRequest from(PaymentRefundLineRequest request) {
        return new ExternalPaymentRefundLineRequest(
                request.orderItemId(),
                request.refundAmount()
        );
    }
}
