package com.goods.auction.infrastructure.messaging.kafka.consumer;

import com.goods.auction.application.service.AuctionPaymentConfirmService;
import com.goods.auction.infrastructure.messaging.kafka.KafkaTopics;
import com.goods.auction.infrastructure.messaging.kafka.message.OrderConfirmedMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class OrderConfirmedConsumer {

    private final AuctionPaymentConfirmService auctionPaymentConfirmService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaTopics.ORDER_CONFIRMED)
    public void handle(String payload) throws Exception {
        EventEnvelope<OrderConfirmedMessage> envelope =
                objectMapper.readValue(payload, new TypeReference<>() {});
        OrderConfirmedMessage message = envelope.payload();

        if (message.auctionId() == null) {
            return;
        }

        auctionPaymentConfirmService.confirm(message.auctionId(),
                                             envelope.aggregateId(),
                                             envelope.recipientId(),
                                             message.findPaidAt(envelope.occurredAt()),
                                             LocalDateTime.now());
    }
}
