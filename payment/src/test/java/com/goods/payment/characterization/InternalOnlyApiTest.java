package com.goods.payment.characterization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

class InternalOnlyApiTest extends PaymentCharacterizationTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/payments/orders",
            "/api/payments/cancellations",
            "/api/payments/seller/refunds/confirm",
            "/api/payments/auctions/bid-fees"
    })
    void 서비스끼리만_쓰는_API는_게이트웨이가_여는_경로에_없다(String path) throws Exception {
        mockMvc.perform(asMember(post(path), UUID.randomUUID(), "SELLER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }
}
