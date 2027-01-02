package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.infrastructure.messaging.kafka.contract.CardConfirmResultMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.CardConfirmResultStatus;
import com.goods.common.event.contract.EventEnvelope;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
public class KafkaCardConfirmResultEventPublisher implements CardConfirmResultEventPublisher {

    private static final String CARD_CONFIRM_RESULT_EVENT_TYPE = "CARD_CONFIRM_RESULT";
    private static final String PAYMENT_SOURCE = "payment-service";
    private static final ZoneId TOSS_ZONE = ZoneId.of("Asia/Seoul");

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final IdGenerator idGenerator;

    public KafkaCardConfirmResultEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            IdGenerator idGenerator
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.idGenerator = idGenerator;
    }

    @Override
    public void publishConfirmSucceeded(UUID orderId,
                                        LocalDateTime approvedAt)
    {
        publish(new CardConfirmResultMessage(
                idGenerator.generateUuid(),
                orderId,
                CardConfirmResultStatus.SUCCESS,
                null,
                toInstant(approvedAt),
                Instant.now()
        ));
    }

    @Override
    public void publishConfirmFailed(UUID orderId, String failReason) {
        publish(new CardConfirmResultMessage(
                idGenerator.generateUuid(),
                orderId,
                CardConfirmResultStatus.FAILED,
                failReason,
                null,
                Instant.now()
        ));
    }

    @Override
    public void publishApprovalCanceled(UUID orderId,
                                        LocalDateTime approvedAt,
                                        String cancelReason)
    {
        publish(new CardConfirmResultMessage(
                idGenerator.generateUuid(),
                orderId,
                CardConfirmResultStatus.FAILED,
                cancelReason,
                toInstant(approvedAt),
                Instant.now()
        ));
    }

    private Instant toInstant(LocalDateTime tossTime) {
        return tossTime.atZone(TOSS_ZONE).toInstant();
    }

    private void publish(CardConfirmResultMessage event) {
        try {
            String traceId = event.eventId().toString();
            EventEnvelope<CardConfirmResultMessage> envelope = new EventEnvelope<>(
                    event.eventId(),
                    CARD_CONFIRM_RESULT_EVENT_TYPE,
                    PAYMENT_SOURCE,
                    event.orderId(),
                    null,
                    event.occurredAt(),
                    traceId,
                    event
            );
            String message = objectMapper.writeValueAsString(envelope);
            kafkaTemplate.send(KafkaTopics.CARD_CONFIRM_RESULT, String.valueOf(event.orderId()), message);
        } catch (Exception e) {
            log.error("CardConfirmResultMessage 직렬화에 실패했습니다. orderId={}", event.orderId(), e);
            throw new RuntimeException("CardConfirmResultMessage 직렬화에 실패했습니다.", e);
        }
    }
}
