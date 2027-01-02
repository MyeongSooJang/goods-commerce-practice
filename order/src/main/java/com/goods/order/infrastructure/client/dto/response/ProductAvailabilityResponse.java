package com.goods.order.infrastructure.client.dto.response;

import com.goods.order.domain.enumtype.ProductOrderStatus;

import java.util.UUID;

public record ProductAvailabilityResponse(
        UUID productId,
        UUID sellerId,
        String name,
        Long price,
        String thumbnailKeySnapshot,
        ProductOrderStatus productOrderStatus
) {
}
