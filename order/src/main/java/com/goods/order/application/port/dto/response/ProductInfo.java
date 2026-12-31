package com.goods.order.application.port.dto.response;

import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.model.OrderProduct;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductInfo(
        UUID productId,
        UUID sellerId,
        String name,
        BigDecimal price,
        String thumbnailKeySnapshot,
        ProductOrderStatus productOrderStatus
) {

    public OrderProduct createOrderProduct(int quantity) {
        return new OrderProduct(
                productId,
                sellerId,
                name,
                price,
                quantity,
                thumbnailKeySnapshot,
                productOrderStatus
        );
    }
}
