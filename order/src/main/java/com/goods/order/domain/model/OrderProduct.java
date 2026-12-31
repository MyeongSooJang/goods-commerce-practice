package com.goods.order.domain.model;

import com.goods.order.domain.enumtype.ProductOrderStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderProduct(
        UUID productId,
        UUID sellerId,
        String name,
        BigDecimal price,
        int quantity,
        String thumbnailKey,
        ProductOrderStatus status
) {

    public void validateOrderable() {
        status.validateOrderable();
    }
}
