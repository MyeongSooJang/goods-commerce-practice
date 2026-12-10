package com.goods.cart.cart.infrastructure.kafka;

import com.goods.cart.cart.application.port.CartEventPort;
import com.goods.cart.cart.infrastructure.kafka.event.CartItemAddedEvent;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link CartEventPort}의 Kafka 구현이다. envelope 없이 메시지 JSON을 바로 보낸다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaCartEventAdapter implements CartEventPort {

    static final String CART_ITEM_ADDED_TOPIC = "cart.item.added";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public void notifyCartItemAdded(UUID memberId, UUID productId) {
        try {
            CartItemAddedEvent event = new CartItemAddedEvent(memberId, productId);
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(CART_ITEM_ADDED_TOPIC, memberId.toString(), payload);
        } catch (JacksonException e) {
            log.warn("장바구니 이벤트 발행 실패 memberId={}, productId={}", memberId, productId, e);
        }
    }
}
