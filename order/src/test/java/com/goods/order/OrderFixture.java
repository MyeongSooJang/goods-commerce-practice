package com.goods.order;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.model.OrderProduct;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class OrderFixture {

    private OrderFixture() {
    }

    public static Order order(UUID buyerId, OrderProduct... products) {
        return Order.create(
                UUID.randomUUID().toString().substring(0, 14),
                buyerId,
                "주소",
                "상세",
                "12345",
                "수령인",
                "01000000000",
                List.of(products)
        );
    }

    public static OrderProduct product(UUID sellerId, long price, int quantity) {
        return product(sellerId, BigDecimal.valueOf(price), quantity, ProductOrderStatus.ORDERABLE);
    }

    public static OrderProduct product(UUID sellerId, BigDecimal price, int quantity, ProductOrderStatus status) {
        return new OrderProduct(UUID.randomUUID(), sellerId, "상품", price, quantity, null, status);
    }
}
