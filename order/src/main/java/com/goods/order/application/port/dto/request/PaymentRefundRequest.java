package com.goods.order.application.port.dto.request;

import com.goods.order.domain.enumtype.PaymentRefundType;

import java.util.List;
import java.util.UUID;

public record PaymentRefundRequest(
        UUID orderId,
        UUID buyerMemberId,
        UUID orderCancelRequestId,
        PaymentRefundType refundType,
        String reason,
        List<PaymentRefundLineRequest> items
) {
}
