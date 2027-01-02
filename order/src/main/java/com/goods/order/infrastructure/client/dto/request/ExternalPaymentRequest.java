package com.goods.order.infrastructure.client.dto.request;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ExternalPaymentRequest(
        UUID orderId,
        UUID buyerId,
        long totalPrice,
        Instant requestedAt,
        List<ExternalOrderLineRequest> orderLines
) {
}
