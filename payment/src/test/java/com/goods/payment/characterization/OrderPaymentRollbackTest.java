package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class OrderPaymentRollbackTest extends PaymentCharacterizationTest {

    @Test
    void 에스크로_저장이_DB_제약으로_실패하면_지갑_차감이_되돌려지고_실패로_응답한다() throws Exception {
        UUID buyerId = memberWithBalance(50_000);
        PaymentLineFixture paidLine = line(10_000);
        payWithWallet(UUID.randomUUID(), buyerId, List.of(paidLine));
        UUID duplicateOrderId = UUID.randomUUID();
        PaymentLineFixture duplicateLine = new PaymentLineFixture(paidLine.orderItemId(), UUID.randomUUID(), 12_000);

        mockMvc.perform(post("/internal/payments/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPaymentJson(duplicateOrderId, buyerId, duplicateLine)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.reasonCode").value("INTERNAL_ERROR"));

        assertThat(balanceOf(buyerId)).isEqualTo(40_000);
        assertThat(escrowsOf(duplicateOrderId)).isEmpty();
        assertThat(outboxCount("ORDER_PAYMENT_RESULT", duplicateOrderId.toString())).isEqualTo(1);
    }

    private String orderPaymentJson(UUID orderId, UUID buyerId, PaymentLineFixture line) {
        return """
                {
                  "orderId": "%s",
                  "buyerId": "%s",
                  "totalPrice": %d,
                  "requestedAt": "2026-01-01T03:00:00Z",
                  "orderLines": [
                    {"orderItemId": "%s", "sellerId": "%s", "unitPriceSnapshot": %d, "quantity": 1, "lineTotalPrice": %d}
                  ]
                }
                """.formatted(orderId, buyerId, line.amount(), line.orderItemId(), line.sellerId(), line.amount(), line.amount());
    }
}
