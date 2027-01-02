package com.goods.payment.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goods.payment.application.event.OutboxEventPendingTrigger;
import com.goods.payment.domain.entity.OutboxEvent;
import com.goods.payment.domain.enumtype.OutboxStatus;
import com.goods.payment.domain.repository.OutboxRepository;
import com.goods.payment.domain.service.IdGenerator;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaCardConfirmResultEventPublisherTest {

    private static final LocalDateTime APPROVED_AT = LocalDateTime.of(2027, 1, 2, 9, 30);

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final InMemoryOutboxRepository outboxRepository = new InMemoryOutboxRepository();
    private final ApplicationEventPublisher applicationEventPublisher = mock(ApplicationEventPublisher.class);
    private final KafkaCardConfirmResultEventPublisher publisher = new KafkaCardConfirmResultEventPublisher(
            outboxRepository,
            jsonMapper,
            applicationEventPublisher,
            new IdGenerator());

    @Test
    void 결과_메시지는_주문_ID를_키로_outbox에_저장하고_발행_트리거를_남긴다() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        publisher.publishConfirmFailed(orderId, "카드 거절");

        // then
        OutboxEvent saved = savedEvent();
        assertThat(saved.getTopic()).isEqualTo(KafkaTopics.CARD_CONFIRM_RESULT);
        assertThat(saved.getEventType()).isEqualTo("CARD_CONFIRM_RESULT");
        assertThat(saved.getAggregateId()).isEqualTo(orderId.toString());
        JsonNode payload = savedPayload();
        assertThat(payload.get("status").asString()).isEqualTo("FAILED");
        assertThat(payload.get("fail_reason").asString()).isEqualTo("카드 거절");
        assertThat(payload.get("approvedAt").isNull()).isTrue();
        verify(applicationEventPublisher).publishEvent(any(OutboxEventPendingTrigger.class));
    }

    @Test
    void 저장에_실패하면_예외를_던지고_발행_트리거를_남기지_않는다() {
        // given
        OutboxRepository failingRepository = mock(OutboxRepository.class);
        given(failingRepository.save(any())).willThrow(new IllegalStateException("저장 실패"));
        KafkaCardConfirmResultEventPublisher failingPublisher = new KafkaCardConfirmResultEventPublisher(
                failingRepository,
                jsonMapper,
                applicationEventPublisher,
                new IdGenerator());

        // when, then
        assertThatThrownBy(() -> failingPublisher.publishConfirmSucceeded(UUID.randomUUID(), APPROVED_AT))
                .isInstanceOf(RuntimeException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        verify(applicationEventPublisher, never()).publishEvent(any(OutboxEventPendingTrigger.class));
    }

    @Test
    void 승인_성공_메시지에는_토스_승인_시각이_한국_시각_기준으로_담긴다() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        publisher.publishConfirmSucceeded(orderId, APPROVED_AT);

        // then
        JsonNode payload = savedPayload();
        assertThat(payload.get("status").asString()).isEqualTo("SUCCESS");
        assertThat(payload.get("approvedAt").asString()).isEqualTo("2027-01-02T00:30:00Z");
    }

    @Test
    void 승인_뒤_취소한_결제는_승인_시각이_담긴_실패_메시지로_알린다() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        publisher.publishApprovalCanceled(orderId, APPROVED_AT, "결제 기한 경과");

        // then
        JsonNode payload = savedPayload();
        assertThat(payload.get("status").asString()).isEqualTo("FAILED");
        assertThat(payload.get("fail_reason").asString()).isEqualTo("결제 기한 경과");
        assertThat(payload.get("approvedAt").asString()).isEqualTo("2027-01-02T00:30:00Z");
    }

    private OutboxEvent savedEvent() {
        return outboxRepository.findByStatus(OutboxStatus.PENDING).getFirst();
    }

    private JsonNode savedPayload() {
        return jsonMapper.readTree(savedEvent().getPayload()).get("payload");
    }
}
