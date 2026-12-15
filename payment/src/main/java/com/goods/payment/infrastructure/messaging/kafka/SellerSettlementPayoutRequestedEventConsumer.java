package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.application.service.SettlementPayoutService;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.infrastructure.messaging.kafka.contract.SellerSettlementPayoutRequestedMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.SettlementPayoutType;
import com.goods.common.event.contract.EventEnvelope;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * settlement -> payment 정산 지급 요청 이벤트를 소비하고 wallet 적립을 처리하는 Kafka consumer(소비기)다.
 */
@Component
public class SellerSettlementPayoutRequestedEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(SellerSettlementPayoutRequestedEventConsumer.class);
    private static final String SELLER_SETTLEMENT_PAYOUT_REQUESTED_EVENT_TYPE = "SELLER_SETTLEMENT_PAYOUT_REQUESTED";
    private static final TypeReference<EventEnvelope<SellerSettlementPayoutRequestedMessage>>
            SELLER_SETTLEMENT_PAYOUT_REQUESTED_ENVELOPE_TYPE = new TypeReference<>() {
    };

    private final SettlementPayoutService settlementPayoutService;
    private final ObjectMapper objectMapper;

    public SellerSettlementPayoutRequestedEventConsumer(
            SettlementPayoutService settlementPayoutService,
            ObjectMapper objectMapper
    ) {
        this.settlementPayoutService = settlementPayoutService;
        this.objectMapper = objectMapper;
    }

    /**
     * 지급 요청 이벤트를 처리하고 결과를 payment -> settlement 이벤트로 발행한다.
     * <p>
     * - 비재시도 비즈니스 실패(예: WALLET_NOT_FOUND)는 SettlementPayoutService가 FAILED 결과 이벤트로 반영한다.
     * - 그 외 예외는 Kafka 에러 처리기로 전파해 retry(재시도)/DLQ(사후처리큐) 정책에 위임한다.
     */
    @KafkaListener(
            topics = KafkaTopics.SETTLEMENT_PAYOUT_REQUESTED,
            groupId = KafkaConsumerGroups.PAYMENT_SERVICE,
            containerFactory = "sellerSettlementPayoutRequestedKafkaListenerContainerFactory"
    )
    public void listen(String eventJson) {
        EventEnvelope<SellerSettlementPayoutRequestedMessage> envelope = readEnvelope(eventJson);
        validateEnvelope(envelope);
        SellerSettlementPayoutRequestedMessage event = envelope.payload();

        validateEvent(event);

        try {
            settlementPayoutService.payout(new SettlementPayoutCommand(
                    event.eventId(),
                    event.settlementId(),
                    event.sellerMemberId(),
                    event.payoutAmount().longValueExact(),
                    resolveSettlementReferenceType(event.settlementType())
            ));
        } catch (RuntimeException e) {
            // RETRYABLE 오류는 Kafka 에러 처리기에서 재시도/백오프를 수행하도록 전파한다.
            log.warn("[PayoutRetryDelegated] settlementId={} message={}", event.settlementId(), e.getMessage(), e);
            throw e;
        }
    }

    private EventEnvelope<SellerSettlementPayoutRequestedMessage> readEnvelope(String eventJson) {
        try {
            return objectMapper.readValue(eventJson, SELLER_SETTLEMENT_PAYOUT_REQUESTED_ENVELOPE_TYPE);
        } catch (Exception e) {
            log.error("판매자 정산 지급 요청 이벤트 엔벌로프 역직렬화에 실패했습니다.", e);
            throw new RuntimeException("판매자 정산 지급 요청 이벤트 엔벌로프 역직렬화에 실패했습니다.", e);
        }
    }

    private void validateEnvelope(EventEnvelope<SellerSettlementPayoutRequestedMessage> envelope) {
        Objects.requireNonNull(envelope, "판매자 정산 지급 요청 엔벌로프는 필수입니다.");
        if (envelope.eventId() == null) {
            throw new IllegalArgumentException("eventId는 필수입니다.");
        }
        if (!SELLER_SETTLEMENT_PAYOUT_REQUESTED_EVENT_TYPE.equals(envelope.eventType())) {
            throw new IllegalArgumentException("지원하지 않는 eventType입니다. eventType=" + envelope.eventType());
        }
        if (envelope.source() == null || envelope.source().isBlank()) {
            throw new IllegalArgumentException("source는 필수입니다.");
        }
        if (envelope.aggregateId() == null) {
            throw new IllegalArgumentException("aggregateId는 필수입니다.");
        }
        if (envelope.occurredAt() == null) {
            throw new IllegalArgumentException("occurredAt은 필수입니다.");
        }
        if (envelope.traceId() == null || envelope.traceId().isBlank()) {
            throw new IllegalArgumentException("traceId는 필수입니다.");
        }
        if (envelope.payload() == null) {
            throw new IllegalArgumentException("payload는 필수입니다.");
        }
        if (!Objects.equals(envelope.aggregateId(), envelope.payload().settlementId())) {
            throw new IllegalArgumentException("aggregateId와 payload.settlementId는 일치해야 합니다.");
        }
        if (envelope.recipientId() != null
                && !Objects.equals(envelope.recipientId(), envelope.payload().sellerMemberId())) {
            throw new IllegalArgumentException("recipientId와 payload.sellerMemberId는 일치해야 합니다.");
        }
    }

    /**
     * settlement payout 요청 이벤트의 필수 필드와 기본 형식을 검증한다.
     */
    private void validateEvent(SellerSettlementPayoutRequestedMessage event) {
        Objects.requireNonNull(event, "판매자 정산 지급 요청 이벤트는 필수입니다.");
        if (event.eventId() == null) {
            throw new IllegalArgumentException("eventId는 필수입니다.");
        }
        if (event.settlementId() == null) {
            throw new IllegalArgumentException("settlementId는 필수입니다.");
        }
        if (event.sellerMemberId() == null) {
            throw new IllegalArgumentException("sellerMemberId는 필수입니다.");
        }
        if (event.settlementType() == null) {
            throw new IllegalArgumentException("settlementType은 필수입니다.");
        }
        if (event.payoutAmount() == null || event.payoutAmount().compareTo(java.math.BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("지급 금액은 0보다 커야 합니다.");
        }
        if (event.requestedAt() == null) {
            throw new IllegalArgumentException("requestedAt은 필수입니다.");
        }
    }

    private WalletTransactionReferenceType resolveSettlementReferenceType(SettlementPayoutType settlementPayoutType) {
        return switch (settlementPayoutType) {
            case MONTHLY -> WalletTransactionReferenceType.MONTHLY_SETTLEMENT;
            case PARTIAL -> WalletTransactionReferenceType.PARTIAL_SETTLEMENT;
        };
    }

}

