package com.goods.order.infrastructure.client.dto.request;

import java.util.UUID;

public record ExternalOrderLineRequest(
        UUID orderItemId,
        UUID sellerId,
        long unitPriceSnapshot,
        int quantity,
        long lineTotalPrice
) {
}
