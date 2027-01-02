package com.goods.notification.infrastructure.messaging.kafka;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.notification.application.service.NotificationService;
import com.goods.notification.config.JacksonConfig;
import com.goods.notification.infrastructure.messaging.kafka.consumer.NotificationEventConsumer;
import com.goods.notification.infrastructure.messaging.kafka.dlq.classifier.DefaultNotificationConsumerExceptionClassifier;
import com.goods.notification.infrastructure.messaging.kafka.dlq.model.NotificationConsumerFailureDecision;
import com.goods.notification.infrastructure.messaging.kafka.dlq.model.NotificationDlqReason;
import com.goods.notification.infrastructure.messaging.kafka.dlq.publisher.NotificationDlqPublisher;
import com.goods.notification.infrastructure.messaging.kafka.handler.AuctionClosedSoldNotificationEventHandler;
import com.goods.notification.infrastructure.messaging.kafka.handler.AuctionWonNotificationEventHandler;
import com.goods.notification.infrastructure.messaging.kafka.handler.NotificationEventHandlerRegistry;
import com.goods.notification.infrastructure.messaging.kafka.handler.OrderCreatedNotificationEventHandler;
import com.goods.notification.infrastructure.messaging.kafka.handler.OrderPaymentResultNotificationEventHandler;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

class NotificationDecimalAmountTest {

    private final NotificationService notificationService = mock(NotificationService.class);
    private final NotificationDlqPublisher dlqPublisher = mock(NotificationDlqPublisher.class);
    private final ObjectMapper objectMapper = new JacksonConfig().objectMapper();
    private final NotificationEventConsumer consumer = new NotificationEventConsumer(
            objectMapper,
            new NotificationEventHandlerRegistry(List.of(
                    new AuctionWonNotificationEventHandler(notificationService, objectMapper),
                    new AuctionClosedSoldNotificationEventHandler(notificationService, objectMapper),
                    new OrderCreatedNotificationEventHandler(notificationService, objectMapper),
                    new OrderPaymentResultNotificationEventHandler(notificationService, objectMapper))),
            new DefaultNotificationConsumerExceptionClassifier(),
            dlqPublisher);

    @ParameterizedTest
    @CsvSource({
            "AUCTION_WON, finalPrice, 1000.5",
            "AUCTION_WON, finalPrice, 1000.00",
            "AUCTION_CLOSED_SOLD, finalPrice, 1000.5",
            "ORDER_CREATED, totalPrice, 1000.5",
            "ORDER_PAYMENT_RESULT, amount, 1000.5"
    })
    void 금액에_소수점이_있는_이벤트는_알림을_만들지_않고_DLQ로_보낸다(String eventType, String amountField, String amount) {
        consumer.listen("""
                {"eventId": "%s", "eventType": "%s", "source": "test", "aggregateId": "%s",
                 "occurredAt": "2027-01-01T03:00:00Z", "traceId": "trace-1", "payload": {"%s": %s}}
                """.formatted(UUID.randomUUID(), eventType, UUID.randomUUID(), amountField, amount));

        verify(dlqPublisher).publish(
                anyString(),
                anyString(),
                any(JacksonException.class),
                eq(NotificationConsumerFailureDecision.dlq(NotificationDlqReason.INVALID_EVENT_PAYLOAD)));
        verifyNoInteractions(notificationService);
    }
}
