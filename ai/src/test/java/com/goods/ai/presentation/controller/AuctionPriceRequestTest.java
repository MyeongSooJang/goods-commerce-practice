package com.goods.ai.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.ai.application.dto.AuctionPriceRecommendationResult;
import com.goods.ai.application.service.AuctionPriceRecommendationService;
import com.goods.ai.infrastructure.config.JacksonConfig;
import com.goods.ai.presentation.exception.AiExceptionHandler;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(classes = {AuctionPriceRecommendationController.class, AiExceptionHandler.class, JacksonConfig.class})
@ImportAutoConfiguration({JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class, WebMvcAutoConfiguration.class})
class AuctionPriceRequestTest {

    @Autowired private WebApplicationContext context;
    @MockitoBean private AuctionPriceRecommendationService recommendationService;

    @ParameterizedTest
    @ValueSource(strings = {"72000.5", "72000.00", "0", "-1", "null"})
    void 소수점이_있거나_0_이하이거나_없는_현재가는_400으로_거절한다(String currentBidPrice) throws Exception {
        recommend(currentBidPrice).andExpect(status().isBadRequest());
    }

    @Test
    void 정수_금액이면_추천가를_정수로_반환한다() throws Exception {
        given(recommendationService.recommend(any()))
                .willReturn(new AuctionPriceRecommendationResult(80_000, 76_000, "이유", "안내"));

        recommend("72000")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recommendedBidPrice").value(76_000));
    }

    private ResultActions recommend(String currentBidPrice) throws Exception {
        return MockMvcBuilders.webAppContextSetup(context).build()
                .perform(post("/api/ai/auction-price-recommendation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"auctionId": "%s", "productId": "%s", "productName": "경매 상품",
                                 "currentBidPrice": %s, "startPrice": 50000, "bidUnit": 1000,
                                 "nextMinimumBidPrice": 73000, "bidCount": 8, "remainingSeconds": 3600,
                                 "auctionStatus": "ACTIVE"}
                                """.formatted(UUID.randomUUID(), UUID.randomUUID(), currentBidPrice)));
    }
}
