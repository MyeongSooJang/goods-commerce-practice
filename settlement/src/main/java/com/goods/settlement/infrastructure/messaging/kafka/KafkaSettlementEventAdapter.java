package com.goods.settlement.infrastructure.messaging.kafka;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.settlement.application.event.OutboxEventPendingTrigger;
import com.goods.settlement.application.port.SettlementEventPort;
import com.goods.settlement.domain.entity.OutboxEvent;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.SettlementType;
import com.goods.settlement.domain.repository.OutboxRepository;
import com.goods.settlement.infrastructure.messaging.kafka.contract.SellerSettlementPayoutRequestedMessage;
import com.goods.settlement.infrastructure.messaging.kafka.contract.SettlementPayoutType;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link SettlementEventPort}의 Kafka 구현이다.
 * 지급 요청은 outbox에 저장해 커밋 뒤 릴레이가 보낸다.
 */
@Slf4j
@Component
public class KafkaSettlementEventAdapter implements SettlementEventPort {

    private static final String SELLER_SETTLEMENT_PAYOUT_REQUESTED_EVENT_TYPE = "SELLER_SETTLEMENT_PAYOUT_REQUESTED";
    private static final String SETTLEMENT_SOURCE = "settlement-service";
    private static final ZoneId KOREA_ZONE_ID = ZoneId.of("Asia/Seoul");

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher applicationEventPublisher;

    public KafkaSettlementEventAdapter(
            OutboxRepository outboxRepository,
            ObjectMapper objectMapper,
            ApplicationEventPublisher applicationEventPublisher
    ) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Override
    public void requestPayout(Settlement settlement, LocalDateTime requestedAt) {
        SettlementPayoutType payoutType = convertPayoutType(settlement.getSettlementType());
        saveOutbox(new SellerSettlementPayoutRequestedMessage(
                UUID.randomUUID(),
                settlement.getSettlementId(),
                payoutType,
                settlement.getSellerId(),
                settlement.getSettlementYear(),
                settlement.getSettlementMonth(),
                settlement.getFinalSettlementAmount(),
                requestedAt
        ));
    }

    /** 호출한 트랜잭션에 outbox를 저장하고, 커밋 뒤 릴레이가 돌도록 트리거를 남긴다. */
    private void saveOutbox(SellerSettlementPayoutRequestedMessage message) {
        try {
            EventEnvelope<SellerSettlementPayoutRequestedMessage> envelope = new EventEnvelope<>(
                    message.eventId(),
                    SELLER_SETTLEMENT_PAYOUT_REQUESTED_EVENT_TYPE,
                    SETTLEMENT_SOURCE,
                    message.settlementId(),
                    message.sellerMemberId(),
                    message.requestedAt().atZone(KOREA_ZONE_ID).toInstant(),
                    resolveTraceId(message),
                    message
            );
            String payload = objectMapper.writeValueAsString(envelope);
            outboxRepository.save(OutboxEvent.create(
                    KafkaTopics.SETTLEMENT_PAYOUT_REQUESTED,
                    SELLER_SETTLEMENT_PAYOUT_REQUESTED_EVENT_TYPE,
                    String.valueOf(message.settlementId()),
                    envelope.traceId(),
                    payload
            ));
            applicationEventPublisher.publishEvent(new OutboxEventPendingTrigger());
        } catch (Exception exception) {
            log.error("정산 지급 요청 outbox 저장 직렬화에 실패했습니다. settlementId={}", message.settlementId(), exception);
            throw new RuntimeException("정산 지급 요청 outbox 저장에 실패했습니다.", exception);
        }
    }

    private String resolveTraceId(SellerSettlementPayoutRequestedMessage message) {
        UUID eventId = message.eventId();
        if (eventId != null) {
            return eventId.toString();
        }
        return "settlement-seller-settlement-payout-requested";
    }

    private SettlementPayoutType convertPayoutType(SettlementType settlementType) {
        return switch (settlementType) {
            case MONTHLY -> SettlementPayoutType.MONTHLY;
            case PARTIAL -> SettlementPayoutType.PARTIAL;
        };
    }
}
