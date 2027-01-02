package com.goods.auction.infrastructure.messaging.kafka.consumer;

import com.goods.auction.application.service.BidUpdateService;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeChargeCompletedMessage;
import com.goods.common.event.contract.EventEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class BidFeeChargeCompletedConsumer {

    private final BidUpdateService bidUpdateService;
    private final ObjectMapper objectMapper;

    /**
     * 결제 성공 결과 한 건을 확정한다. 묶음 확정이 실패했을 때 BidFeeChargeCompletedBatchConsumer가 건별로 호출한다.
     */
    public void handle(String payload) throws Exception {
        EventEnvelope<BidFeeChargeCompletedMessage> envelope
                = objectMapper.readValue(payload, new TypeReference<>() {});
        BidFeeChargeCompletedMessage message = envelope.payload();

        bidUpdateService.activate(message.auctionId(), message.bidId());
    }
}
