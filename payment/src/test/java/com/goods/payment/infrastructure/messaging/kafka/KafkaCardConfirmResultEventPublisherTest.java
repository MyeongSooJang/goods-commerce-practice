package com.goods.payment.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.goods.payment.domain.service.IdGenerator;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaCardConfirmResultEventPublisherTest {

    private static final LocalDateTime APPROVED_AT = LocalDateTime.of(2027, 1, 2, 9, 30);

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
    private final KafkaCardConfirmResultEventPublisher publisher =
            new KafkaCardConfirmResultEventPublisher(kafkaTemplate, jsonMapper, new IdGenerator());

    @Test
    void 승인_성공_메시지에는_토스_승인_시각이_한국_시각_기준으로_담긴다() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        publisher.publishConfirmSucceeded(orderId, APPROVED_AT);

        // then
        JsonNode payload = publishedPayload(orderId);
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
        JsonNode payload = publishedPayload(orderId);
        assertThat(payload.get("status").asString()).isEqualTo("FAILED");
        assertThat(payload.get("fail_reason").asString()).isEqualTo("결제 기한 경과");
        assertThat(payload.get("approvedAt").asString()).isEqualTo("2027-01-02T00:30:00Z");
    }

    private JsonNode publishedPayload(UUID orderId) {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.CARD_CONFIRM_RESULT), eq(orderId.toString()), message.capture());
        return jsonMapper.readTree(message.getValue()).get("payload");
    }
}
