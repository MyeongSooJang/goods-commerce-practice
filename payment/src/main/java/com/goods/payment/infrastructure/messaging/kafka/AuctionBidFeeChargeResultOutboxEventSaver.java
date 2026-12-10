package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.event.OutboxEventPendingTrigger;
import com.goods.payment.domain.entity.OutboxEvent;
import com.goods.payment.domain.repository.OutboxRepository;
import com.goods.payment.infrastructure.messaging.kafka.contract.BidFeeChargeFailedMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.BidFeeChargeSucceededMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 경매 입찰 보증금 처리 결과 이벤트를 payment outbox에 저장한다.
 */
@Slf4j
@Component
public class AuctionBidFeeChargeResultOutboxEventSaver {

    private static final String PAYMENT_SOURCE = "payment-service";

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher applicationEventPublisher;

    public AuctionBidFeeChargeResultOutboxEventSaver(
            OutboxRepository outboxRepository,
            ObjectMapper objectMapper,
            ApplicationEventPublisher applicationEventPublisher
    ) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Transactional
    public void saveSuccess(String eventType, BidFeeChargeSucceededMessage event) {
        save(KafkaTopics.AUCTION_BID_FEE_CHARGE_SUCCEEDED, eventType, String.valueOf(event.auctionId()),
                succeededEnvelope(eventType, event));
    }

    @Transactional
    public void saveFailure(String eventType, BidFeeChargeFailedMessage event) {
        save(KafkaTopics.AUCTION_BID_FEE_CHARGE_FAILED, eventType, String.valueOf(event.auctionId()),
                failedEnvelope(eventType, event));
    }

    /**
     * 한 묶음의 처리 결과를 목록 순서대로 저장한다. 호출자의 트랜잭션에 합류하고, 발행 트리거는 마지막에 한 번만 낸다.
     */
    @Transactional
    public void saveAll(
            String succeededType, List<BidFeeChargeSucceededMessage> succeeded,
            String failedType, List<BidFeeChargeFailedMessage> failed
    ) {
        succeeded.forEach(event -> persist(KafkaTopics.AUCTION_BID_FEE_CHARGE_SUCCEEDED, succeededType,
                String.valueOf(event.auctionId()), succeededEnvelope(succeededType, event)));
        failed.forEach(event -> persist(KafkaTopics.AUCTION_BID_FEE_CHARGE_FAILED, failedType,
                String.valueOf(event.auctionId()), failedEnvelope(failedType, event)));
        if (!succeeded.isEmpty() || !failed.isEmpty()) {
            applicationEventPublisher.publishEvent(new OutboxEventPendingTrigger());
        }
    }

    private EventEnvelope<BidFeeChargeSucceededMessage> succeededEnvelope(String eventType, BidFeeChargeSucceededMessage event) {
        return new EventEnvelope<>(
                event.eventId(),
                eventType,
                PAYMENT_SOURCE,
                event.auctionId(),
                null,
                event.occurredAt(),
                resolveTraceId(event.eventId(), event.bidId(), "payment-bid-fee-charge-succeeded"),
                event
        );
    }

    private EventEnvelope<BidFeeChargeFailedMessage> failedEnvelope(String eventType, BidFeeChargeFailedMessage event) {
        return new EventEnvelope<>(
                event.eventId(),
                eventType,
                PAYMENT_SOURCE,
                event.auctionId(),
                null,
                event.occurredAt(),
                resolveTraceId(event.eventId(), event.bidId(), "payment-bid-fee-charge-failed"),
                event
        );
    }

    private void save(String topic, String eventType, String aggregateId, EventEnvelope<?> envelope) {
        persist(topic, eventType, aggregateId, envelope);
        applicationEventPublisher.publishEvent(new OutboxEventPendingTrigger());
    }

    private void persist(String topic, String eventType, String aggregateId, EventEnvelope<?> envelope) {
        try {
            String message = objectMapper.writeValueAsString(envelope);
            OutboxEvent outboxEvent = OutboxEvent.create(
                    topic,
                    eventType,
                    aggregateId,
                    envelope.traceId(),
                    message
            );
            outboxRepository.save(outboxEvent);
        } catch (Exception e) {
            log.error("경매 입찰 보증금 처리 결과 이벤트 직렬화에 실패했습니다. topic={} aggregateId={}", topic, aggregateId, e);
            throw new RuntimeException("경매 입찰 보증금 처리 결과 이벤트 직렬화에 실패했습니다.", e);
        }
    }

    private String resolveTraceId(UUID eventId, UUID bidId, String fallback) {
        if (bidId != null) {
            return bidId.toString();
        }
        if (eventId != null) {
            return eventId.toString();
        }
        return fallback;
    }
}
