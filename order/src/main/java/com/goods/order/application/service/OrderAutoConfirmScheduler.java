package com.goods.order.application.service;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderAutoConfirmScheduler {

    private static final int AUTO_CONFIRM_DAYS = 7;

    private final OrderRepository orderRepository;
    private final OrderConfirmService orderConfirmService;

    @Scheduled(fixedDelay = 3600000) // 1시간마다
    public void autoConfirm() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(AUTO_CONFIRM_DAYS);
        List<Order> orders = orderRepository.findByStatusAndDeliveredAtBefore(OrderStatus.DELIVERED, threshold);

        orders.forEach(order -> confirm(order.getOrderId()));
    }

    private void confirm(UUID orderId) {
        try {
            orderConfirmService.confirmAutomatically(orderId);
            log.info("자동 구매 확정 처리. orderId={}", orderId);
        } catch (Exception e) {
            log.error("자동 구매 확정 실패. orderId={}", orderId, e);
        }
    }
}
