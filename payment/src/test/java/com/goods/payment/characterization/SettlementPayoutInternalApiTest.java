package com.goods.payment.characterization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class SettlementPayoutInternalApiTest extends PaymentCharacterizationTest {

    @Test
    void 정산금_입금_요청이_성공하면_200이고_판매자_지갑에_입금된다() throws Exception {
        UUID sellerId = memberWithBalance(1_000);

        mockMvc.perform(post("/internal/payments/settlement-payouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutJson(UUID.randomUUID(), sellerId, "50000")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertThat(balanceOf(sellerId)).isEqualTo(51_000);
    }

    @Test
    void 같은_정산의_입금_요청이_다시_와도_200이고_한_번만_입금하고_알림_이벤트도_한_번만_발행한다() throws Exception {
        UUID sellerId = memberWithBalance(0);
        UUID settlementId = UUID.randomUUID();
        mockMvc.perform(post("/internal/payments/settlement-payouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutJson(settlementId, sellerId, "50000")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/internal/payments/settlement-payouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutJson(settlementId, sellerId, "50000")))
                .andExpect(status().isOk());

        assertThat(balanceOf(sellerId)).isEqualTo(50_000);
        assertThat(outboxCount("SELLER_SETTLEMENT_PAYOUT_RESULT", settlementId.toString())).isEqualTo(1);
    }

    @Test
    void 소수점이_있는_지급_금액은_400을_반환하고_입금하지_않는다() throws Exception {
        UUID sellerId = memberWithBalance(0);

        mockMvc.perform(post("/internal/payments/settlement-payouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutJson(UUID.randomUUID(), sellerId, "50000.5")))
                .andExpect(status().isBadRequest());

        assertThat(balanceOf(sellerId)).isEqualTo(0);
    }

    @Test
    void 지급_금액이_0이면_400과_정산_지급_요청_오류_코드를_반환한다() throws Exception {
        UUID sellerId = memberWithBalance(0);

        mockMvc.perform(post("/internal/payments/settlement-payouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutJson(UUID.randomUUID(), sellerId, "0")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_SETTLEMENT_PAYOUT_REQUEST"));

        assertThat(balanceOf(sellerId)).isEqualTo(0);
    }

    private String payoutJson(UUID settlementId, UUID sellerId, String amount) {
        return """
                {"settlementId": "%s", "sellerMemberId": "%s", "payoutAmount": %s}
                """.formatted(settlementId, sellerId, amount);
    }
}
