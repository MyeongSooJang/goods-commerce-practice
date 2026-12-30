package com.goods.payment.application.dto;

import java.util.UUID;

public record PaymentRefundItemCommand(
        UUID orderItemId,
        long refundAmount
) {
}
