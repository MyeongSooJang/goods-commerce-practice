package com.goods.product.infrastructure.messaging.kafka;

import tools.jackson.core.JacksonException;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.repository.ProductRepository;
import com.goods.product.infrastructure.messaging.kafka.contract.AuctionWonPayload;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.goods.common.event.contract.EventEnvelope;
import com.goods.product.domain.model.Money;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionWonEventConsumer {

    private final ProductRepository productRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    @KafkaListener(topics = KafkaTopics.AUCTION_WON, containerFactory = "auctionWonKafkaListenerContainerFactory")
    public void handle(String message) {
        try {
            EventEnvelope<AuctionWonPayload> envelope = objectMapper.readValue(message, new TypeReference<>() {});
            AuctionWonPayload payload = envelope.payload();

            Product product = productRepository.findByIdWithLock(payload.productId())
                    .orElseThrow(ProductNotFoundException::new);

            product.decreaseStock(1);
            product.updateAuctionFinalPrice(new Money(payload.finalPrice()));
            productRepository.save(product);
            log.debug("경매 낙찰 상품 처리 완료: productId={}, finalPrice={}", payload.productId(), payload.finalPrice());
        } catch (JacksonException e) {
            log.error("경매 낙찰 이벤트 형식 오류: message={}", message, e);
            throw e;
        } catch (ProductNotFoundException e) {
            log.error("경매 낙찰 상품 없음: message={}", message, e);
        } catch (Exception e) {
            log.error("경매 낙찰 이벤트 처리 실패: message={}", message, e);
        }
    }
}
