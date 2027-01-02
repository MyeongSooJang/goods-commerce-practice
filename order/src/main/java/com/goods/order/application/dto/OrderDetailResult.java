package com.goods.order.application.dto;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.OrderType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record OrderDetailResult(
        UUID orderId,
        String orderNumber,
        BigDecimal totalPrice,
        LocalDateTime createdAt,
        String address,
        String addressDetail,
        String zipCode,
        String receiver,
        String receiverPhone,
        Integer itemCount,
        OrderStatus status,
        OrderType orderType,
        Long auctionDepositAmount,
        boolean hasOngoingReturn,
        List<OrderItemDetailResult> items
) {

    public static OrderDetailResult create(
            Order order,
            List<OrderItemDetailResult> items
    ) {
        boolean hasOngoingReturn = items.stream()
                .anyMatch(item -> item.status() == OrderItemStatus.RETURN_REQUESTED);
        return new OrderDetailResult(
                order.getOrderId(),
                order.getOrderNumber(),
                order.getTotalPrice(),
                order.getCreatedAt(),
                order.getAddress(),
                order.getAddressDetail(),
                order.getZipCode(),
                order.getReceiver(),
                order.getReceiverPhone(),
                order.getItemCount(),
                order.getStatus(),
                order.getOrderType(),
                order.getAuctionDepositAmount(),
                hasOngoingReturn,
                items
        );
    }
}
