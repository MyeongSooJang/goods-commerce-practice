package com.goods.product.infrastructure.messaging.kafka;

import com.goods.product.application.event.OutboxEventPendingTrigger;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.domain.entity.OutboxEvent;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.repository.OutboxEventRepository;
import com.goods.product.infrastructure.messaging.kafka.message.ProductCreatedMessage;
import com.goods.product.infrastructure.messaging.kafka.message.ProductDeletedMessage;
import com.goods.product.infrastructure.messaging.kafka.message.ProductThumbnailChangedMessage;
import com.goods.product.infrastructure.messaging.kafka.message.ProductUpdatedMessage;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * {@link ProductEventPort}의 Kafka 구현이다.
 * 모든 메시지를 호출한 트랜잭션에 outbox로 저장하고, 커밋 뒤 릴레이가 Kafka로 보낸다.
 */
@Component
@RequiredArgsConstructor
public class KafkaProductEventAdapter implements ProductEventPort {

    private static final String AGGREGATE_TYPE_PRODUCT = "PRODUCT";

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void announceProductCreated(Product product) {
        String sourceUpdatedAt = formatNullable(product.getUpdatedAt());
        String now = Instant.now().toString();
        ProductCreatedMessage message = new ProductCreatedMessage(
                UUID.randomUUID().toString(),
                product.getProductId().toString(),
                product.getTitle(),
                product.getTitle(),
                product.getCategory().getName(),
                product.getDescription(),
                product.getStatus().name(),
                sourceUpdatedAt,
                now,
                now
        );

        saveOutboxEvent(product.getProductId(),
                        ProductEventTypes.PRODUCT_CREATED,
                        KafkaTopics.PRODUCT_CREATED,
                        serialize(message));
    }

    @Override
    public void announceProductUpdated(Product product) {
        String sourceUpdatedAt = formatNullable(product.getUpdatedAt());
        String now = Instant.now().toString();
        ProductUpdatedMessage message = new ProductUpdatedMessage(
                UUID.randomUUID().toString(),
                product.getProductId().toString(),
                product.getTitle(),
                product.getTitle(),
                product.getCategory().getName(),
                product.getDescription(),
                product.getStatus().name(),
                sourceUpdatedAt,
                now,
                now
        );

        saveOutboxEvent(product.getProductId(),
                        ProductEventTypes.PRODUCT_UPDATED,
                        KafkaTopics.PRODUCT_UPDATED,
                        serialize(message));
    }

    @Override
    public void announceThumbnailChanged(UUID productId, String thumbnailKey) {
        String now = Instant.now().toString();
        ProductThumbnailChangedMessage message = new ProductThumbnailChangedMessage(
                UUID.randomUUID().toString(),
                productId.toString(),
                thumbnailKey,
                now
        );

        saveOutboxEvent(productId,
                        ProductEventTypes.PRODUCT_THUMBNAIL_CHANGED,
                        KafkaTopics.PRODUCT_THUMBNAIL_CHANGED,
                        serialize(message));
    }

    @Override
    public void announceProductDeleted(Product product) {
        String sourceUpdatedAt = formatNullable(product.getUpdatedAt());
        String now = Instant.now().toString();
        ProductDeletedMessage message = new ProductDeletedMessage(
                UUID.randomUUID().toString(),
                product.getProductId().toString(),
                sourceUpdatedAt,
                now,
                now
        );

        saveOutboxEvent(product.getProductId(),
                        ProductEventTypes.PRODUCT_DELETED,
                        KafkaTopics.PRODUCT_DELETED,
                        serialize(message));
    }

    private void saveOutboxEvent(
            UUID aggregateId,
            String eventType,
            String topic,
            String payload
    ) {
        outboxEventRepository.save(OutboxEvent.create(
                aggregateId,
                AGGREGATE_TYPE_PRODUCT,
                eventType,
                topic,
                aggregateId.toString(),
                payload
        ));
        eventPublisher.publishEvent(new OutboxEventPendingTrigger());
    }

    private String serialize(Object message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (Exception e) {
            throw new IllegalStateException("Product outbox 이벤트 직렬화에 실패했습니다.", e);
        }
    }

    private String formatNullable(LocalDateTime time) {
        return time != null ? time.toString() : null;
    }
}
