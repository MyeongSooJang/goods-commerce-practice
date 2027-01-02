package com.goods.order.application.service;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentService {

    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final ClaimRepository claimRepository;
    private final OrderEventPort orderEventPort;
    private final OrderRefundService orderRefundService;
    private final TransactionTemplate transactionTemplate;

    public void applyPaymentResult(UUID orderId,
                                   String paymentStatus,
                                   Instant approvedAt,
                                   Instant receivedAt)
    {
        if (PaymentStatus.from(paymentStatus).isFailed()) {
            transactionTemplate.executeWithoutResult(status -> handlePaymentFailed(findOrderForUpdate(orderId), approvedAt));
            return;
        }

        Instant paidAt = Objects.requireNonNullElse(approvedAt, receivedAt);
        UUID refundRequestId = UUID.randomUUID();
        Claims refundClaims = transactionTemplate.execute(
                status -> handlePaymentSuccess(findOrderForUpdate(orderId), refundRequestId, paidAt)
        );
        if (!refundClaims.isEmpty()) {
            orderRefundService.requestRefund(refundRequestId);
        }
    }

    private void handlePaymentFailed(Order order, Instant approvedAt) {
        log.warn("결제 실패 이벤트 수신. orderId={}", order.getOrderId());
        boolean canceled = order.cancelByPaymentFailure(LocalDateTime.now());
        if (!canceled) {
            log.info("결제 실패로 취소할 주문이 아니어서 그대로 둡니다. orderId={}, type={}, status={}",
                    order.getOrderId(), order.getOrderType(), order.getStatus());
            announceIfLostWinPaidInTime(order, approvedAt);
            return;
        }
        orderEventPort.announcePaymentFailed(order);
    }

    private Claims handlePaymentSuccess(Order order,
                                        UUID refundRequestId,
                                        Instant paidAt)
    {
        if (order.confirmPaidAt(paidAt)) {
            deliveryRepository.saveAll(order.prepareDeliveries());
            orderEventPort.announceOrderConfirmed(order, paidAt);
            return new Claims(List.of());
        }

        Claims previousClaims = new Claims(claimRepository.findAllByOrderId(order.getOrderId()));
        Claims refundClaims = order.refundUnacceptedPayment(previousClaims,
                                                            refundRequestId,
                                                            paidAt,
                                                            LocalDateTime.now());
        claimRepository.saveAll(refundClaims.claims());
        announceIfLostWinPaidInTime(order, paidAt);
        log.warn("확정할 수 없는 주문의 결제 성공 수신. orderId={}, status={}, refundItemCount={}",
                 order.getOrderId(), order.getStatus(), refundClaims.claims().size());
        return refundClaims;
    }

    private void announceIfLostWinPaidInTime(Order order, Instant paidAt) {
        if (order.isLostWinPaidInTime(paidAt)) {
            orderEventPort.announceLostWinPaymentRefunded(order, paidAt);
        }
    }

    private Order findOrderForUpdate(UUID orderId) {
        return orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
    }
}
