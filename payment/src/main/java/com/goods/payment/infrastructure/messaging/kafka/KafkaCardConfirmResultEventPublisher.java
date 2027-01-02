package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.event.OutboxEventPendingTrigger;
import com.goods.payment.domain.entity.OutboxEvent;
import com.goods.payment.domain.repository.OutboxRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.infrastructure.messaging.kafka.contract.CardConfirmResultMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.CardConfirmResultStatus;
import com.goods.common.event.contract.EventEnvelope;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaCardConfirmResultEventPublisher implements CardConfirmResultEventPublisher {

    private static final String CARD_CONFIRM_RESULT_EVENT_TYPE = "CARD_CONFIRM_RESULT";
    private static final String PAYMENT_SOURCE = "payment-service";
    private static final ZoneId TOSS_ZONE = ZoneId.of("Asia/Seoul");

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final IdGenerator idGenerator;

    @Override
    @Transactional
    public void publishConfirmSucceeded(UUID orderId,
                                        LocalDateTime approvedAt)
    {
        saveOutbox(new CardConfirmResultMessage(
                idGenerator.generateUuid(),
                orderId,
                CardConfirmResultStatus.SUCCESS,
                null,
                toInstant(approvedAt),
                Instant.now()
        ));
    }

    @Override
    @Transactional
    public void publishConfirmFailed(UUID orderId, String failReason) {
        saveOutbox(new CardConfirmResultMessage(
                idGenerator.generateUuid(),
                orderId,
                CardConfirmResultStatus.FAILED,
                failReason,
                null,
                Instant.now()
        ));
    }

    @Override
    @Transactional
    public void publishApprovalCanceled(UUID orderId,
                                        LocalDateTime approvedAt,
                                        String cancelReason)
    {
        saveOutbox(new CardConfirmResultMessage(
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

    private void saveOutbox(CardConfirmResultMessage event) {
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
            outboxRepository.save(OutboxEvent.create(
                    KafkaTopics.CARD_CONFIRM_RESULT,
                    CARD_CONFIRM_RESULT_EVENT_TYPE,
                    String.valueOf(event.orderId()),
                    traceId,
                    message));
            applicationEventPublisher.publishEvent(new OutboxEventPendingTrigger());
        } catch (Exception e) {
            log.error("CardConfirmResultMessage 저장에 실패했습니다. orderId={}", event.orderId(), e);
            throw new RuntimeException("CardConfirmResultMessage 저장에 실패했습니다.", e);
        }
    }
}
