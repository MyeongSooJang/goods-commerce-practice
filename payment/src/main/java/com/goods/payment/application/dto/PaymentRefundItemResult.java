package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.enumtype.PaymentRefundItemStatus;
import java.util.UUID;

public record PaymentRefundItemResult(
        UUID orderItemId,
        PaymentRefundItemStatus status,
        long refundAmount
) {

    public PaymentRefundItemResult(PaymentRefundItem item) {
        this(item.getOrderItemId(), item.getStatus(), item.getRefundAmount().amount());
    }
}
