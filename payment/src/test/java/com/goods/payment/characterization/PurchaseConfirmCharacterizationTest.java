package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.infrastructure.messaging.kafka.OrderPurchaseConfirmedEventConsumer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PurchaseConfirmCharacterizationTest extends PaymentCharacterizationTest {

    private static final String SETTLEMENT_CANDIDATE_CREATED = "SETTLEMENT_CANDIDATE_CREATED";

    @Autowired
    private OrderPurchaseConfirmedEventConsumer consumer;

    @Test
    void 구매확정되면_그_판매자의_몫만_풀리고_정산_후보가_발행된다() throws Exception {
        // given
        UUID confirmedSellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture confirmed = line(confirmedSellerId, 22_000);
        PaymentLineFixture other = line(28_000);
        payWithWallet(orderId, memberWithBalance(50_000), List.of(confirmed, other));

        // when
        consumer.listen(purchaseConfirmedEvent(orderId, confirmedSellerId));

        // then
        assertThat(escrowOf(orderId, confirmed.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.RELEASED);
        assertThat(escrowAmount(orderId, confirmed.orderItemId())).isEqualTo(22_000);
        assertThat(escrowOf(orderId, other.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(outboxCount(SETTLEMENT_CANDIDATE_CREATED,
                escrowOf(orderId, confirmed.orderItemId()).getEscrowId().toString())).isEqualTo(1);
    }

    @Test
    void 같은_구매확정이_다시_와도_정산_후보는_한_번만_발행된다() throws Exception {
        // given
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture confirmed = line(sellerId, 22_000);
        payWithWallet(orderId, memberWithBalance(22_000), List.of(confirmed));
        consumer.listen(purchaseConfirmedEvent(orderId, sellerId));

        // when
        consumer.listen(purchaseConfirmedEvent(orderId, sellerId));

        // then
        assertThat(outboxCount(SETTLEMENT_CANDIDATE_CREATED,
                escrowOf(orderId, confirmed.orderItemId()).getEscrowId().toString())).isEqualTo(1);
    }

    private String purchaseConfirmedEvent(UUID orderId, UUID sellerId) {
        return """
                {
                  "eventId": "%s",
                  "eventType": "ORDER_PURCHASE_CONFIRMED",
                  "source": "order-service",
                  "aggregateId": "%s",
                  "recipientId": "%s",
                  "occurredAt": "2026-01-01T03:00:00Z",
                  "traceId": "%s",
                  "payload": {
                    "eventId": "%s",
                    "orderId": "%s",
                    "sellerMemberId": "%s",
                    "confirmedAt": "2026-01-01T03:00:00Z",
                    "confirmationType": "MANUAL"
                  }
                }
                """.formatted(UUID.randomUUID(), orderId, sellerId, UUID.randomUUID(),
                UUID.randomUUID(), orderId, sellerId);
    }
}
