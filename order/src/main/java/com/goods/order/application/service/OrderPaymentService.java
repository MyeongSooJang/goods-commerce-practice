package com.goods.order.application.service;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentService {

    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final OrderEventPort orderEventPort;

    /** payment가 알려 온 결제 결과를 주문에 반영한다. status는 payment가 보낸 문자열 그대로다. */
    @Transactional
    public void applyPaymentResult(UUID orderId, String paymentStatus) {
        Order order = orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        PaymentStatus status = PaymentStatus.from(paymentStatus);

        if (status.isFailed()) {
            handlePaymentFailed(order);
            return;
        }

        handlePaymentSuccess(order);
    }

    private void handlePaymentFailed(Order order) {
        log.warn("결제 실패 이벤트 수신. orderId={}", order.getOrderId());
        boolean canceled = order.cancelByPaymentFailure(LocalDateTime.now());
        if (!canceled) {
            log.info("결제 실패로 취소할 주문이 아니어서 그대로 둡니다. orderId={}, type={}, status={}",
                    order.getOrderId(), order.getOrderType(), order.getStatus());
            return;
        }
        orderEventPort.announcePaymentFailed(order);
    }

    private void handlePaymentSuccess(Order order) {
        boolean changed = order.confirm();
        if (!changed) {
            log.warn("order 상태 변경 불가. orderId={}", order.getOrderId());
            return;
        }
        deliveryRepository.saveAll(order.prepareDeliveries());
        orderEventPort.announceOrderConfirmed(order);
    }
}
