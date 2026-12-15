package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.application.event.OutboxEventPendingTrigger;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.OutboxEvent;
import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.enumtype.ConfirmationType;
import com.goods.payment.domain.repository.OutboxRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.infrastructure.messaging.kafka.contract.OrderPaymentFailureReason;
import com.goods.payment.infrastructure.messaging.kafka.contract.OrderPaymentResultMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.OrderPaymentResultStatus;
import com.goods.payment.infrastructure.messaging.kafka.contract.OrderRefundResultMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.OrderRefundResultStatus;
import com.goods.payment.infrastructure.messaging.kafka.contract.PayoutFailureReason;
import com.goods.payment.infrastructure.messaging.kafka.contract.SellerSettlementPayoutResultMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.SellerSettlementPayoutResultStatus;
import com.goods.payment.infrastructure.messaging.kafka.contract.SettlementCandidateCreatedMessage;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link PaymentEventPort}의 Kafka 구현이다.
 * 모든 메시지를 호출한 트랜잭션의 outbox에 저장하고, 커밋 뒤 릴레이가 Kafka로 보낸다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaPaymentEventAdapter implements PaymentEventPort {

    private static final String PAYMENT_SOURCE = "payment-service";
    private static final ZoneId KOREA_ZONE_ID = ZoneId.of("Asia/Seoul");

    private static final String ORDER_PAYMENT_RESULT_EVENT_TYPE = "ORDER_PAYMENT_RESULT";
    private static final String ORDER_REFUND_RESULT_EVENT_TYPE = "ORDER_REFUND_RESULT";
    private static final String SETTLEMENT_CANDIDATE_CREATED_EVENT_TYPE = "SETTLEMENT_CANDIDATE_CREATED";

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final IdentifierGenerator identifierGenerator;
    private final SellerSettlementPayoutResultOutboxEventSaver payoutResultOutboxEventSaver;

    @Override
    @Transactional
    public void announceOrderPaymentSucceeded(UUID orderId, UUID buyerMemberId, BigDecimal amount) {
        saveOrderPaymentResult(new OrderPaymentResultMessage(
                UUID.randomUUID(),
                orderId,
                buyerMemberId,
                amount,
                OrderPaymentResultStatus.SUCCESS,
                null,
                Instant.now()
        ));
    }

    @Override
    @Transactional
    public void announceOrderPaymentFailed(
            UUID orderId,
            UUID buyerMemberId,
            BigDecimal amount,
            OrderPaymentFailureCode reason
    ) {
        saveOrderPaymentResult(new OrderPaymentResultMessage(
                UUID.randomUUID(),
                orderId,
                buyerMemberId,
                amount,
                OrderPaymentResultStatus.FAILED,
                OrderPaymentFailureReason.valueOf(reason.name()),
                Instant.now()
        ));
    }

    @Override
    @Transactional
    public void announceOrderRefundSucceeded(PaymentRefund paymentRefund, List<UUID> orderItemIds) {
        OrderRefundResultMessage event = new OrderRefundResultMessage(
                identifierGenerator.generateUuid(),
                paymentRefund.getRefundId(),
                paymentRefund.getOrderId(),
                orderItemIds,
                OrderRefundResultStatus.SUCCESS,
                null,
                Instant.now()
        );
        String traceId = resolveRefundTraceId(event);
        saveOutbox(
                "OrderRefundResultMessage",
                "orderId",
                event.orderId(),
                KafkaTopics.ORDER_REFUND_RESULT,
                ORDER_REFUND_RESULT_EVENT_TYPE,
                traceId,
                () -> new EventEnvelope<>(
                        event.eventId(),
                        ORDER_REFUND_RESULT_EVENT_TYPE,
                        PAYMENT_SOURCE,
                        event.orderId(),
                        null,
                        event.occurredAt(),
                        traceId,
                        event
                )
        );
    }

    @Override
    @Transactional
    public void announceSettlementCandidateCreated(
            Escrow escrow,
            ConfirmationType confirmationType,
            LocalDateTime occurredAt
    ) {
        UUID eventId = identifierGenerator.generateUuid();
        String traceId = eventId.toString();
        saveOutbox(
                "SettlementCandidateCreatedMessage",
                "escrowId",
                escrow.getEscrowId(),
                KafkaTopics.SETTLEMENT_CANDIDATE_CREATED,
                SETTLEMENT_CANDIDATE_CREATED_EVENT_TYPE,
                traceId,
                () -> new EventEnvelope<>(
                        eventId,
                        SETTLEMENT_CANDIDATE_CREATED_EVENT_TYPE,
                        PAYMENT_SOURCE,
                        escrow.getEscrowId(),
                        escrow.getSellerMemberId(),
                        occurredAt.atZone(KOREA_ZONE_ID).toInstant(),
                        traceId,
                        new SettlementCandidateCreatedMessage(
                                eventId,
                                escrow.getOrderId(),
                                escrow.getEscrowId(),
                                escrow.getSellerMemberId(),
                                BigDecimal.valueOf(escrow.getAmount().amount()),
                                escrow.getReleasedAt().atZone(KOREA_ZONE_ID).toInstant(),
                                confirmationType,
                                occurredAt.atZone(KOREA_ZONE_ID).toInstant()
                        )
                )
        );
    }

    @Override
    @Transactional
    public void announceSettlementPayoutSucceeded(SettlementPayoutCommand command, LocalDateTime processedAt) {
        savePayoutResult(command, SellerSettlementPayoutResultStatus.SUCCESS, null, processedAt);
    }

    @Override
    @Transactional
    public void announceSettlementPayoutWalletNotFound(SettlementPayoutCommand command, LocalDateTime processedAt) {
        savePayoutResult(command,
                         SellerSettlementPayoutResultStatus.FAILED,
                         PayoutFailureReason.WALLET_NOT_FOUND,
                         processedAt);
    }

    private void savePayoutResult(
            SettlementPayoutCommand command,
            SellerSettlementPayoutResultStatus status,
            PayoutFailureReason failureReason,
            LocalDateTime processedAt
    ) {
        payoutResultOutboxEventSaver.save(new SellerSettlementPayoutResultMessage(
                identifierGenerator.generateUuid(),
                command.requestEventId(),
                command.settlementId(),
                command.sellerMemberId(),
                BigDecimal.valueOf(command.payoutAmount()),
                status,
                failureReason,
                processedAt
        ));
    }

    private void saveOrderPaymentResult(OrderPaymentResultMessage event) {
        String traceId = event.eventId().toString();
        saveOutbox(
                "OrderPaymentResultMessage",
                "orderId",
                event.orderId(),
                KafkaTopics.ORDER_PAYMENT_RESULT,
                ORDER_PAYMENT_RESULT_EVENT_TYPE,
                traceId,
                () -> new EventEnvelope<>(
                        event.eventId(),
                        ORDER_PAYMENT_RESULT_EVENT_TYPE,
                        PAYMENT_SOURCE,
                        event.orderId(),
                        event.buyerMemberId(),
                        event.occurredAt(),
                        traceId,
                        event
                )
        );
    }

    /** 환불 결과는 refundId를 우선 traceId로 쓴다. */
    private String resolveRefundTraceId(OrderRefundResultMessage event) {
        if (event.refundId() != null) {
            return event.refundId().toString();
        }
        return event.eventId().toString();
    }

    /**
     * 메시지 키로 aggregateId를 쓰는 outbox 이벤트를 저장하고, 커밋 뒤 릴레이가 돌도록 트리거를 남긴다.
     * 직렬화나 저장에 실패하면 로그를 남기고 RuntimeException으로 감싸 호출한 트랜잭션을 되돌린다.
     */
    private void saveOutbox(
            String messageName,
            String keyName,
            UUID key,
            String topic,
            String eventType,
            String traceId,
            Supplier<EventEnvelope<?>> envelopeSupplier
    ) {
        try {
            String message = objectMapper.writeValueAsString(envelopeSupplier.get());
            outboxRepository.save(OutboxEvent.create(topic, eventType, String.valueOf(key), traceId, message));
            applicationEventPublisher.publishEvent(new OutboxEventPendingTrigger());
        } catch (Exception e) {
            log.error("{} 직렬화에 실패했습니다. {}={}", messageName, keyName, key, e);
            throw new RuntimeException(messageName + " 직렬화에 실패했습니다.", e);
        }
    }
}
