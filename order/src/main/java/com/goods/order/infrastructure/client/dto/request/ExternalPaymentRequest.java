package com.goods.order.infrastructure.client.dto.request;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ExternalPaymentRequest(
        UUID orderId,
        UUID buyerId,
        BigDecimal totalPrice,
        Instant requestedAt,
        List<ExternalOrderLineRequest> orderLines
) {

    public ExternalPaymentRequest {
        totalPrice = totalPrice.setScale(0, RoundingMode.HALF_UP);
    }
}
