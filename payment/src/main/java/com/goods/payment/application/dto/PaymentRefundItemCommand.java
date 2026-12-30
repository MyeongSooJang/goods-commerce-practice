package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.PaymentRefundItem;
import java.util.UUID;

public record PaymentRefundItemCommand(
        UUID orderItemId,
        long refundAmount
) {

    public PaymentRefundItemCommand(PaymentRefundItem item) {
        this(item.getOrderItemId(), item.getRefundAmount().amount());
    }
}
