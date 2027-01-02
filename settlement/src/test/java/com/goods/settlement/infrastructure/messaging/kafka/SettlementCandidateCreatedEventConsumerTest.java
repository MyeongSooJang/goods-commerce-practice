package com.goods.settlement.infrastructure.messaging.kafka;

import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import com.goods.settlement.infrastructure.config.JacksonConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.settlement.application.dto.SettlementItemCreateCommand;
import com.goods.settlement.application.service.SettlementItemRegistrationService;
import com.goods.settlement.domain.model.Money;
import com.goods.settlement.infrastructure.messaging.kafka.exception.SettlementKafkaValidationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SettlementCandidateCreatedEventConsumerTest {

    private final SettlementItemRegistrationService registrationService = mock(SettlementItemRegistrationService.class);
    private final SettlementCandidateCreatedEventConsumer consumer =
            new SettlementCandidateCreatedEventConsumer(registrationService, new JacksonConfig().objectMapper());

    @Test
    void 정산_후보_이벤트를_받으면_원_단위_금액으로_정산_항목을_등록한다() {
        UUID escrowId = UUID.randomUUID();

        consumer.listen(candidateCreated(escrowId, "50000"));

        ArgumentCaptor<SettlementItemCreateCommand> captor = ArgumentCaptor.forClass(SettlementItemCreateCommand.class);
        verify(registrationService).registerSettlementItem(captor.capture());
        assertThat(captor.getValue().escrowId()).isEqualTo(escrowId);
        assertThat(captor.getValue().grossAmount()).isEqualTo(new Money(50_000L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"50000.5", "50000.00"})
    void 금액에_소수점이_있는_이벤트는_검증_실패로_거절하고_등록하지_않는다(String grossAmount) {
        assertThatThrownBy(() -> consumer.listen(candidateCreated(UUID.randomUUID(), grossAmount)))
                .isInstanceOf(SettlementKafkaValidationException.class);

        verifyNoInteractions(registrationService);
    }

    @Test
    void 금액이_0인_이벤트는_검증_실패로_거절하고_등록하지_않는다() {
        assertThatThrownBy(() -> consumer.listen(candidateCreated(UUID.randomUUID(), "0")))
                .isInstanceOf(SettlementKafkaValidationException.class);

        verifyNoInteractions(registrationService);
    }

    private String candidateCreated(UUID escrowId, String grossAmount) {
        UUID orderId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        return """
                {
                  "eventId": "%s",
                  "eventType": "SETTLEMENT_CANDIDATE_CREATED",
                  "source": "payment-service",
                  "aggregateId": "%s",
                  "recipientId": "%s",
                  "occurredAt": "2026-01-01T03:00:00Z",
                  "traceId": "trace-1",
                  "payload": {
                    "eventId": "%s",
                    "orderId": "%s",
                    "escrowId": "%s",
                    "sellerMemberId": "%s",
                    "grossAmount": %s,
                    "releasedAt": "2026-01-01T03:00:00Z",
                    "confirmationType": "MANUAL",
                    "occurredAt": "2026-01-01T03:00:00Z"
                  }
                }
                """.formatted(UUID.randomUUID(), escrowId, sellerId, UUID.randomUUID(), orderId, escrowId, sellerId, grossAmount);
    }
}
