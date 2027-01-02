package com.goods.order.infrastructure.client.dto.response;

import java.util.UUID;

public record PaymentResultResponse(
        UUID orderId,
        Long amount,
        String status,
        String reasonCode) {
}
