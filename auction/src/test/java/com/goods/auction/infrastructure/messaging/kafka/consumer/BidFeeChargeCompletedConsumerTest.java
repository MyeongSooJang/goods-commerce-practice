package com.goods.auction.infrastructure.messaging.kafka.consumer;

import static org.mockito.BDDMockito.then;

import com.goods.auction.application.service.BidUpdateService;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeChargeCompletedMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class BidFeeChargeCompletedConsumerTest {

    @Mock
    BidUpdateService bidUpdateService;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void 보증금_처리_성공_결과를_받으면_그_입찰을_확정한다() throws Exception {
        UUID auctionId = UUID.randomUUID();
        UUID bidId = UUID.randomUUID();
        BidFeeChargeCompletedConsumer consumer = new BidFeeChargeCompletedConsumer(bidUpdateService, objectMapper);

        consumer.handle(toEnvelopeJson(bidId, auctionId));

        then(bidUpdateService).should().activate(auctionId, bidId);
    }

    private String toEnvelopeJson(UUID bidId, UUID auctionId) {
        return objectMapper.writeValueAsString(new EventEnvelope<>(
                UUID.randomUUID(),
                "BID_FEE_CHARGE_SUCCEEDED",
                "payment-service",
                auctionId,
                null,
                Instant.now(),
                "mock-trace-id",
                new BidFeeChargeCompletedMessage(UUID.randomUUID(), bidId, auctionId, Instant.now())));
    }
}
