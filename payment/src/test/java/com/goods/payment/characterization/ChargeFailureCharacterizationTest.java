package com.goods.payment.characterization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ChargeFailureCharacterizationTest extends PaymentCharacterizationTest {

    @Test
    void 결제창에서_실패한_충전은_리다이렉트_실패로_기록된다() throws Exception {
        // given
        String pgOrderId = createCharge(memberWithBalance(0), 10_000);

        // when
        ResultActions result = failCharge(pgOrderId);

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chargeStatus").value("REDIRECT_FAILED"));
    }

    @Test
    void 이미_실패한_충전에_실패가_다시_와도_실패_상태를_그대로_돌려준다() throws Exception {
        // given
        String pgOrderId = createCharge(memberWithBalance(0), 10_000);
        failCharge(pgOrderId);

        // when
        ResultActions result = failCharge(pgOrderId);

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chargeStatus").value("REDIRECT_FAILED"));
    }

    private String createCharge(UUID memberId, long amount) throws Exception {
        String response = mockMvc.perform(asMember(post("/api/payments/charge"), memberId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": %d}
                                """.formatted(amount)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.pgOrderId");
    }

    private ResultActions failCharge(String pgOrderId) throws Exception {
        return mockMvc.perform(post("/api/payments/charge/fail")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"orderId": "%s", "code": "USER_CANCEL", "message": "사용자가 결제를 취소했습니다."}
                        """.formatted(pgOrderId)));
    }
}
