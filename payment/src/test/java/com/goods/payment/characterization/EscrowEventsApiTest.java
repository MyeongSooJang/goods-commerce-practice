package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.infrastructure.messaging.kafka.OrderPurchaseConfirmedEventConsumer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * 판매자 에스크로 이력 API가 저장된 기록 없이 에스크로와 환불 항목에서 사건을 만들어 주는지 실제 DB로 확인한다.
 */
class EscrowEventsApiTest extends PaymentCharacterizationTest {

    @Autowired
    private OrderPurchaseConfirmedEventConsumer consumer;

    @Test
    void 같은_판매자의_환불된_상품과_정산_완료된_상품의_사건이_나오고_다른_판매자의_몫은_나오지_않는다() throws Exception {
        // given
        UUID sellerId = UUID.randomUUID();
        UUID buyerId = memberWithBalance(80_000);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture refunded = line(sellerId, 22_000);
        PaymentLineFixture confirmed = line(sellerId, 28_000);
        payWithWallet(orderId, buyerId, List.of(refunded, confirmed, line(30_000)));
        cancel(orderId, buyerId, refunded.orderItemId(), 22_000);
        consumer.listen(purchaseConfirmedEvent(orderId, sellerId));

        // when & then
        mockMvc.perform(asMember(get("/api/payments/seller/orders/{orderId}/escrow-transactions", orderId), sellerId, "SELLER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[?(@.transactionType=='HOLD')].amount").value(containsInAnyOrder(22_000, 28_000)))
                .andExpect(jsonPath("$.data[?(@.transactionType=='REFUND')].amount").value(22_000))
                .andExpect(jsonPath("$.data[?(@.transactionType=='REFUND')].afterAmount").value(0))
                .andExpect(jsonPath("$.data[?(@.transactionType=='RELEASE')].amount").value(28_000));
    }

    private void cancel(UUID orderId, UUID buyerId, UUID itemId, long amount) throws Exception {
        mockMvc.perform(post("/internal/payments/cancellations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s",
                                  "buyerMemberId": "%s",
                                  "orderCancelRequestId": "%s",
                                  "refundType": "PARTIAL",
                                  "reason": "단순 변심",
                                  "items": [{"orderItemId": "%s", "refundAmount": %d}]
                                }
                                """.formatted(orderId, buyerId, UUID.randomUUID(), itemId, amount)))
                .andExpect(status().isOk());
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
