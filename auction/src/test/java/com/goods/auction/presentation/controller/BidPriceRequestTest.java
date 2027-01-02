package com.goods.auction.presentation.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class BidPriceRequestTest {

    @Autowired private WebApplicationContext context;
    @MockitoBean @SuppressWarnings("rawtypes") private KafkaTemplate kafkaTemplate;

    @ParameterizedTest
    @ValueSource(strings = {"11000.5", "0", "-1000", "null"})
    void 소수이거나_0_이하이거나_없는_입찰가는_400으로_거절한다(String bidPrice) throws Exception {
        placeBid(bidPrice).andExpect(status().isBadRequest());
    }

    @Test
    void 정수_입찰가는_형식_검증을_통과해_경매를_찾는다() throws Exception {
        placeBid("11000").andExpect(status().isNotFound());
    }

    private ResultActions placeBid(String bidPrice) throws Exception {
        return MockMvcBuilders.webAppContextSetup(context).build()
                .perform(post("/api/auctions/{auctionId}/bids", UUID.randomUUID())
                        .header("X-Member-Id", UUID.randomUUID())
                        .header("X-Member-Role", "USER")
                        .header("X-Session-Id", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bidPrice\": %s}".formatted(bidPrice)));
    }
}
