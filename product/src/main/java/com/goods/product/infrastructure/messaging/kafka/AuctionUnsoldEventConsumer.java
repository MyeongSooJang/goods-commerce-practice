package com.goods.product.infrastructure.messaging.kafka;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.product.application.service.AuctionStockRestoreService;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.infrastructure.messaging.kafka.contract.AuctionClosedPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionUnsoldEventConsumer {

    private static final String AUCTION_CLOSED_UNSOLD = "AUCTION_CLOSED_UNSOLD";

    private final AuctionStockRestoreService auctionStockRestoreService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaTopics.AUCTION_CLOSED)
    public void handle(String message) {
        try {
            EventEnvelope<AuctionClosedPayload> envelope = objectMapper.readValue(message, new TypeReference<>() {});
            if (!AUCTION_CLOSED_UNSOLD.equals(envelope.eventType())) {
                return;
            }
            if (envelope.payload() == null || envelope.payload().productId() == null) {
                log.warn("상품 ID가 없는 유찰 메시지를 건너뜁니다. auctionId={}", envelope.aggregateId());
                return;
            }
            auctionStockRestoreService.restore(envelope.payload().productId());
        } catch (JacksonException e) {
            log.error("유찰 메시지를 읽지 못했습니다. message={}", message, e);
        } catch (ProductNotFoundException e) {
            log.error("유찰된 상품을 찾지 못했습니다. message={}", message, e);
        }
    }
}
