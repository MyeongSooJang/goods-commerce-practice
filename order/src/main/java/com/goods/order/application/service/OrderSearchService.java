package com.goods.order.application.service;

import com.goods.order.application.dto.OrderDetailResult;
import com.goods.order.application.dto.OrderItemDetailResult;
import com.goods.order.application.dto.OrderListItemResult;
import com.goods.order.application.dto.PaymentValidationResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderType;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OrderSearchService {

    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final ClaimRepository claimRepository;

    @Value("${cloud.aws.s3.base-url}")
    private String s3BaseUrl;

    public Page<OrderListItemResult> findByMemberId(UUID memberId, OrderType orderType, String keyword, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable) {
        LocalDateTime from = startDate != null ? startDate : LocalDateTime.of(2000, 1, 1, 0, 0, 0);
        LocalDateTime to = endDate != null ? endDate : LocalDateTime.of(2999, 12, 31, 23, 59, 59);
        Page<Order> orders = orderRepository.findByBuyerIdAndOrderType(memberId, orderType, keyword, from, to, pageable);
        return orders.map(order -> OrderListItemResult.from(order, s3BaseUrl));
    }

    public boolean hasActiveOrder(UUID memberId) {
        return orderRepository.existsActiveByBuyerId(memberId);
    }

    public OrderDetailResult findOrderDetail(UUID orderId, UUID memberId) {
        Order order = orderRepository.findByOrderIdAndBuyerId(orderId, memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        Claims claims = new Claims(claimRepository.findAllByOrderId(orderId));

        List<OrderItemDetailResult> orderItems = order.getItems().stream()
                .map(item -> {
                    UUID deliveryId = deliveryRepository.findByOrderItemId(item.getOrderItemId())
                            .map(Delivery::getDeliveryId)
                            .orElse(null);
                    return OrderItemDetailResult.create(
                            item,
                            deliveryId,
                            claims.findReturnRejectReason(item),
                            s3BaseUrl
                    );
                })
                .toList();

        return OrderDetailResult.create(order, orderItems);
    }

    public PaymentValidationResult getPaymentValidation(UUID orderId, long amount) {
        Order order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        order.validatePayableAt(LocalDateTime.now());
        order.validatePaymentAmount(new Money(amount));

        return PaymentValidationResult.from(order);
    }
}
