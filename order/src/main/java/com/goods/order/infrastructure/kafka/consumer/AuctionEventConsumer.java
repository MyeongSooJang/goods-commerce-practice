package com.goods.order.infrastructure.kafka.consumer;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.type.TypeReference;
import com.goods.order.application.dto.AuctionOrderCreateCommand;
import com.goods.order.application.service.OrderAuctionCancelService;
import com.goods.order.application.service.OrderAuctionCreateService;
import com.goods.order.infrastructure.kafka.KafkaTopics;
import com.goods.order.infrastructure.kafka.event.AuctionWonEvent;
import com.goods.common.event.contract.EventEnvelope;
import java.time.LocalDateTime;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionEventConsumer {

    private static final String AUCTION_CLOSED_UNSOLD = "AUCTION_CLOSED_UNSOLD";
    private static final TypeReference<EventEnvelope<AuctionWonEvent>> ENVELOPE_TYPE = new TypeReference<>() {};

    private final OrderAuctionCreateService orderAuctionCreateService;
    private final OrderAuctionCancelService orderAuctionCancelService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaTopics.AUCTION_WON, groupId = "order-group", containerFactory = "auctionListenerContainerFactory")
    public void consumeWon(String message) {
        process(message, orderAuctionCreateService::createFromAuctionWon);
    }

    @KafkaListener(topics = KafkaTopics.AUCTION_SECOND_WON, groupId = "order-group", containerFactory = "auctionListenerContainerFactory")
    public void consumeSecondWon(String message) {
        process(message, command -> orderAuctionCreateService.createFromSecondWon(command, LocalDateTime.now()));
    }

    @KafkaListener(topics = KafkaTopics.AUCTION_CLOSED, groupId = "order-group", containerFactory = "auctionListenerContainerFactory")
    public void consumeClosed(String message) {
        EventEnvelope<AuctionWonEvent> envelope = objectMapper.readValue(message, ENVELOPE_TYPE);
        if (!AUCTION_CLOSED_UNSOLD.equals(envelope.eventType())) {
            return;
        }
        log.info("유찰 이벤트 수신. auctionId={}", envelope.aggregateId());
        orderAuctionCancelService.cancelUnpaidOrders(envelope.aggregateId(), LocalDateTime.now());
    }

    private void process(String message, Consumer<AuctionOrderCreateCommand> creation) {
        EventEnvelope<AuctionWonEvent> envelope = objectMapper.readValue(message, ENVELOPE_TYPE);
        log.info("낙찰 이벤트 수신. eventType={}, auctionId={}, winnerId={}",
                envelope.eventType(), envelope.aggregateId(), envelope.recipientId());
        try {
            creation.accept(toCommand(envelope));
        } catch (Exception e) {
            log.error("낙찰 이벤트 처리 실패. eventType={}, auctionId={}, winnerId={}, payload={}",
                    envelope.eventType(), envelope.aggregateId(), envelope.recipientId(), envelope.payload(), e);
            throw e;
        }
    }

    /** payload가 비어 있어도 예외를 내지 않는다. 중복 주문이면 Service가 기존처럼 경고만 남기고 넘어간다. */
    private AuctionOrderCreateCommand toCommand(EventEnvelope<AuctionWonEvent> envelope) {
        return new AuctionOrderCreateCommand(
                envelope.aggregateId(),
                envelope.recipientId(),
                createWonProduct(envelope.payload())
        );
    }

    private AuctionOrderCreateCommand.WonProduct createWonProduct(AuctionWonEvent event) {
        if (event == null) {
            return null;
        }
        return new AuctionOrderCreateCommand.WonProduct(
                event.productId(),
                event.sellerId(),
                event.auctionTitle(),
                event.thumbnailKey(),
                event.finalPrice(),
                event.orderPrice(),
                event.paymentDueAt()
        );
    }
}
