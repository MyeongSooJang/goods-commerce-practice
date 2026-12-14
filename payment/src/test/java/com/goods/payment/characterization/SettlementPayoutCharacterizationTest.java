package com.goods.payment.characterization;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.infrastructure.messaging.kafka.SellerSettlementPayoutRequestedEventConsumer;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class SettlementPayoutCharacterizationTest extends PaymentCharacterizationTest {

    @Autowired
    private SellerSettlementPayoutRequestedEventConsumer consumer;

    @Test
    void 정산_지급_요청이_오면_판매자_지갑에_지급액이_입금된다() {
        // given
        UUID sellerId = memberWithBalance(1_000);

        // when
        consumer.listen(payoutRequested(UUID.randomUUID(), sellerId, 50_000));

        // then
        assertThat(balanceOf(sellerId)).isEqualTo(51_000);
    }

    @Test
    void 같은_정산의_지급_요청이_다시_와도_한_번만_입금된다() {
        // given
        UUID sellerId = memberWithBalance(0);
        UUID settlementId = UUID.randomUUID();
        consumer.listen(payoutRequested(settlementId, sellerId, 50_000));

        // when
        consumer.listen(payoutRequested(settlementId, sellerId, 50_000));

        // then
        assertThat(balanceOf(sellerId)).isEqualTo(50_000);
    }

    private String payoutRequested(UUID settlementId, UUID sellerId, long amount) {
        UUID eventId = UUID.randomUUID();
        return """
                {
                  "eventId": "%s",
                  "eventType": "SELLER_SETTLEMENT_PAYOUT_REQUESTED",
                  "source": "settlement-service",
                  "aggregateId": "%s",
                  "recipientId": "%s",
                  "occurredAt": "2026-01-01T03:00:00Z",
                  "traceId": "%s",
                  "payload": {
                    "eventId": "%s",
                    "settlementId": "%s",
                    "settlementType": "MONTHLY",
                    "sellerMemberId": "%s",
                    "settlementYear": 2026,
                    "settlementMonth": 1,
                    "payoutAmount": %d,
                    "requestedAt": "2026-01-01T12:00:00"
                  }
                }
                """.formatted(eventId, settlementId, sellerId, UUID.randomUUID(),
                eventId, settlementId, sellerId, amount);
    }
}
