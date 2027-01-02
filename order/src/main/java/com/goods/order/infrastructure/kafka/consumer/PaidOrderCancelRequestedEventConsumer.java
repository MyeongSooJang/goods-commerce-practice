package com.goods.order.infrastructure.kafka.consumer;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.application.service.OrderAuctionCancelService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.infrastructure.kafka.KafkaConsumerGroups;
import com.goods.order.infrastructure.kafka.KafkaTopics;
import com.goods.order.infrastructure.kafka.event.PaidOrderCancelRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class PaidOrderCancelRequestedEventConsumer {

    private static final TypeReference<EventEnvelope<PaidOrderCancelRequestedEvent>> ENVELOPE_TYPE = new TypeReference<>() {};

    private final OrderAuctionCancelService orderAuctionCancelService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = KafkaTopics.PAID_ORDER_CANCEL_REQUESTED,
            groupId = KafkaConsumerGroups.ORDER_GROUP,
            containerFactory = "paidOrderCancelRequestedListenerContainerFactory"
    )
    public void consume(String message) {
        PaidOrderCancelRequestedEvent event = objectMapper.readValue(message, ENVELOPE_TYPE).payload();
        if (event == null) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE);
        }
        orderAuctionCancelService.cancelPaidOrder(event.orderId(), LocalDateTime.now());
    }
}
