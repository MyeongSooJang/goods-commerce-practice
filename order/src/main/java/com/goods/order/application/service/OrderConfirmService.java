package com.goods.order.application.service;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderConfirmService {

    private final OrderRepository orderRepository;
    private final OrderEventPort orderEventPort;

    @Transactional
    public void confirm(UUID orderId, UUID memberId) {
        Order order = orderRepository.findByOrderIdAndBuyerId(orderId, memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new CustomException(ErrorCode.ORDER_CANNOT_CONFIRM);
        }

        order.complete();
        announcePurchaseConfirmedPerSeller(order);
        log.info("구매 확정 완료. orderId={}", orderId);
    }

    @Transactional
    public void confirmItem(UUID orderId, UUID orderItemId, UUID memberId) {
        Order order = orderRepository.findByOrderIdAndBuyerId(orderId, memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        OrderItem orderItem = order.getItems().stream()
                .filter(item -> item.getOrderItemId().equals(orderItemId))
                .findFirst()
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_ITEM_NOT_FOUND));

        if (orderItem.getStatus() != OrderItemStatus.DELIVERED) {
            throw new CustomException(ErrorCode.ORDER_ITEM_CANNOT_CONFIRM);
        }

        orderItem.complete();
        order.completeIfAllItemsCompleted();

        if (order.getStatus() == OrderStatus.COMPLETED) {
            announcePurchaseConfirmedPerSeller(order);
        }

        log.info("단품 구매 확정 완료. orderId={}, orderItemId={}", orderId, orderItemId);
    }

    private void announcePurchaseConfirmedPerSeller(Order order) {
        List<UUID> sellerIds = order.getItems().stream()
                .map(OrderItem::getSellerId)
                .distinct()
                .toList();

        for (UUID sellerId : sellerIds) {
            orderEventPort.announcePurchaseConfirmed(order, sellerId);
        }
    }
}
