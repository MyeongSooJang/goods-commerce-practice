package com.goods.order.infrastructure.kafka;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.OutboxEvent;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.PurchaseConfirmationType;
import com.goods.order.domain.repository.OutboxRepository;
import com.goods.order.infrastructure.kafka.event.LostWinPaymentRefundedEvent;
import com.goods.order.infrastructure.kafka.event.OrderCanceledEvent;
import com.goods.order.infrastructure.kafka.event.OrderCompletedEvent;
import com.goods.order.infrastructure.kafka.event.OrderConfirmedEvent;
import com.goods.order.infrastructure.kafka.event.OrderReturnCompletedEvent;
import com.goods.order.infrastructure.kafka.event.OrderReturnRequestedEvent;
import com.goods.order.infrastructure.kafka.event.PaymentFailedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@link OrderEventPort}의 Kafka outbox 구현이다.
 * 결제 실패는 {@link OutboxEventSaver}로 별도 트랜잭션에 저장하고, 나머지는 호출한 트랜잭션에 저장한다.
 * 저장된 outbox는 {@link OutboxProcessor}가 Kafka로 보낸다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaOrderEventAdapter implements OrderEventPort {

    private final OutboxRepository outboxRepository;
    private final OutboxEventSaver outboxEventSaver;
    private final ObjectMapper objectMapper;

    @Override
    public void announceOrderConfirmed(Order order, Instant paidAt) {
        try {
            String payload = objectMapper.writeValueAsString(OrderConfirmedEvent.envelopeOf(order, paidAt));
            outboxRepository.save(OutboxEvent.create(KafkaTopics.ORDER_CONFIRMED, order.getOrderId().toString(), payload));
        } catch (Exception e) {
            log.error("OrderConfirmedEvent Outbox 저장 실패. orderId={}", order.getOrderId(), e);
        }
    }

    @Override
    public void announceLostWinPaymentRefunded(Order order, Instant paidAt) {
        String payload = objectMapper.writeValueAsString(LostWinPaymentRefundedEvent.envelopeOf(order, paidAt));
        outboxRepository.save(OutboxEvent.create(KafkaTopics.ORDER_LOST_WIN_PAYMENT_REFUNDED,
                                                 order.getOrderId().toString(),
                                                 payload));
    }

    @Override
    public void announcePaymentFailed(Order order) {
        try {
            String payload = objectMapper.writeValueAsString(PaymentFailedEvent.envelopeOf(order));
            outboxEventSaver.save(OutboxEvent.create(KafkaTopics.PAYMENT_FAILED, order.getOrderId().toString(), payload));
        } catch (Exception e) {
            log.error("PaymentFailedEvent Outbox 저장 실패. orderId={}", order.getOrderId(), e);
        }
    }

    @Override
    public void announcePurchaseConfirmed(Order order, UUID sellerId, PurchaseConfirmationType confirmationType) {
        try {
            String payload = objectMapper.writeValueAsString(OrderCompletedEvent.envelopeOf(order, sellerId, confirmationType));
            outboxRepository.save(OutboxEvent.create(KafkaTopics.ORDER_PURCHASE_CONFIRMED, order.getOrderId().toString(), payload));
        } catch (Exception e) {
            log.error("OrderCompletedEvent Outbox 저장 실패. orderId={}, sellerId={}", order.getOrderId(), sellerId, e);
        }
    }

    @Override
    public void announceOrderCanceled(Order order, List<OrderItem> canceledItems, Instant canceledAt) {
        try {
            String payload = objectMapper.writeValueAsString(OrderCanceledEvent.envelopeOf(order, canceledItems, canceledAt));
            outboxRepository.save(OutboxEvent.create(KafkaTopics.ORDER_CANCELED, order.getOrderId().toString(), payload));
        } catch (Exception e) {
            log.error("OrderCanceledEvent Outbox 저장 실패. orderId={}", order.getOrderId(), e);
        }
    }

    @Override
    public void announceReturnRequested(Order order, List<OrderItem> returnItems) {
        try {
            String payload = objectMapper.writeValueAsString(OrderReturnRequestedEvent.envelopeOf(order, returnItems));
            outboxRepository.save(OutboxEvent.create(KafkaTopics.ORDER_RETURN_REQUESTED, order.getOrderId().toString(), payload));
        } catch (Exception e) {
            log.error("OrderReturnRequestedEvent Outbox 저장 실패. orderId={}", order.getOrderId(), e);
        }
    }

    @Override
    public void announceReturnCompleted(
            Order order,
            ReturnRequest returnRequest,
            OrderItem orderItem,
            BigDecimal refundedAmount
    ) {
        try {
            String payload = objectMapper.writeValueAsString(
                    OrderReturnCompletedEvent.envelopeOf(order, returnRequest, orderItem, refundedAmount)
            );
            outboxRepository.save(OutboxEvent.create(
                    KafkaTopics.ORDER_RETURN_COMPLETED,
                    order.getOrderId().toString(),
                    payload
            ));
        } catch (Exception e) {
            log.error("OrderReturnCompletedEvent Outbox 저장 실패. orderId={}, returnRequestId={}",
                    order.getOrderId(), returnRequest.getReturnRequestId(), e);
        }
    }
}
