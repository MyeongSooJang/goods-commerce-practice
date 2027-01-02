package com.goods.auction.infrastructure.messaging.kafka.consumer;

import com.goods.auction.application.service.AuctionPaymentConfirmService;
import com.goods.auction.infrastructure.messaging.kafka.KafkaTopics;
import com.goods.auction.infrastructure.messaging.kafka.message.LostWinPaymentRefundedMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class LostWinPaymentRefundedConsumer {

    private final AuctionPaymentConfirmService auctionPaymentConfirmService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaTopics.ORDER_LOST_WIN_PAYMENT_REFUNDED)
    public void handle(String payload) {
        EventEnvelope<LostWinPaymentRefundedMessage> envelope =
                objectMapper.readValue(payload, new TypeReference<>() {});
        LostWinPaymentRefundedMessage message = envelope.payload();

        auctionPaymentConfirmService.returnLostWinDeposit(message.auctionId(),
                                                          envelope.recipientId(),
                                                          message.findPaidAt(),
                                                          LocalDateTime.now());
    }
}
