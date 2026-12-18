package com.goods.payment.characterization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class WithdrawRequestValidationApiTest extends PaymentCharacterizationTest {

    @Test
    void 필수값이_빠진_출금_요청은_어떤_값이_필요한지_알려_준다() throws Exception {
        mockMvc.perform(asMember(post("/api/payments/withdrawals"), UUID.randomUUID(), "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10000, "bankAccount": "123456789", "accountHolder": "홍길동"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$..message").value("은행은 필수입니다."));
    }

    @Test
    void 지원하지_않는_은행으로는_출금을_요청할_수_없다() throws Exception {
        mockMvc.perform(asMember(post("/api/payments/withdrawals"), UUID.randomUUID(), "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10000, "bankCode": "ABC", "bankAccount": "123456789", "accountHolder": "홍길동"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$..message").value("잘못된 요청입니다."));
    }
}
