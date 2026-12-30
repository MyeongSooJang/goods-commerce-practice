package com.goods.order.infrastructure.kafka.consumer;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.application.service.OrderRefundResultService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.infrastructure.kafka.KafkaConsumerGroups;
import com.goods.order.infrastructure.kafka.KafkaTopics;
import com.goods.order.infrastructure.kafka.event.OrderRefundResultEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class OrderRefundResultEventConsumer {

    private static final TypeReference<EventEnvelope<OrderRefundResultEvent>> ENVELOPE_TYPE = new TypeReference<>() {};

    private final OrderRefundResultService orderRefundResultService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = KafkaTopics.ORDER_REFUND_RESULT,
            groupId = KafkaConsumerGroups.ORDER_GROUP,
            containerFactory = "orderRefundResultListenerContainerFactory"
    )
    public void consume(String message) {
        OrderRefundResultEvent event = objectMapper.readValue(message, ENVELOPE_TYPE).payload();
        if (event == null) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE);
        }
        orderRefundResultService.applyRefundResult(event.orderCancelRequestId(), event.createRefundResult());
    }
}
