package com.goods.order.application.port.dto.response;

import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.model.OrderProduct;

import java.util.UUID;

public record ProductInfo(
        UUID productId,
        UUID sellerId,
        String name,
        Long price,
        String thumbnailKeySnapshot,
        ProductOrderStatus productOrderStatus
) {

    public OrderProduct createOrderProduct(int quantity) {
        return new OrderProduct(
                productId,
                sellerId,
                name,
                price == null ? null : new Money(price),
                quantity,
                thumbnailKeySnapshot,
                productOrderStatus
        );
    }
}
