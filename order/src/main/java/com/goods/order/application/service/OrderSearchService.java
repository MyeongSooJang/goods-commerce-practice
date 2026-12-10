package com.goods.order.application.service;

import com.goods.order.application.dto.OrderDetailResult;
import com.goods.order.application.dto.OrderItemDetailResult;
import com.goods.order.application.dto.OrderListItemResult;
import com.goods.order.application.dto.PaymentValidationResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.OrderType;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OrderSearchService {

    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;

    @Value("${cloud.aws.s3.base-url}")
    private String s3BaseUrl;

    public Page<OrderListItemResult> findByMemberId(UUID memberId, OrderType orderType, String keyword, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable) {
        LocalDateTime from = startDate != null ? startDate : LocalDateTime.of(2000, 1, 1, 0, 0, 0);
        LocalDateTime to = endDate != null ? endDate : LocalDateTime.of(2999, 12, 31, 23, 59, 59);
        Page<Order> orders = orderRepository.findByBuyerIdAndOrderType(memberId, orderType, keyword, from, to, pageable);
        return orders.map(order -> OrderListItemResult.from(order, s3BaseUrl));
    }

    /** 회원 탈퇴 판단용: 최근 주문 100건 중 완료·취소되지 않은 주문이 있는지 답한다. */
    public boolean hasActiveOrder(UUID memberId) {
        Page<OrderListItemResult> orders = findByMemberId(
                memberId,
                null,
                null,
                null,
                null,
                PageRequest.of(0, 100)
        );

        return orders.getContent().stream()
                .map(OrderListItemResult::status)
                .anyMatch(status -> status != OrderStatus.COMPLETED
                        && status != OrderStatus.CANCELED);
    }

    public OrderDetailResult getOrderDetail(UUID orderId, UUID memberId) {
        Order order = orderRepository.findByOrderIdAndBuyerId(orderId, memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        List<OrderItemDetailResult> orderItems = order.getItems().stream()
                .map(item -> {
                    UUID deliveryId = deliveryRepository.findByOrderItemId(item.getOrderItemId())
                            .map(Delivery::getDeliveryId)
                            .orElse(null);
                    return OrderItemDetailResult.from(item, deliveryId, s3BaseUrl);
                })
                .toList();

        return OrderDetailResult.from(order, orderItems);
    }

    public PaymentValidationResult getPaymentValidation(UUID orderId, BigDecimal amount) {
        Order order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        if (amount.compareTo(order.getTotalPrice()) != 0) {
            throw new CustomException(ErrorCode.INVALID_PAYMENT_AMOUNT);
        }

        return PaymentValidationResult.from(order);
    }
}
