package com.goods.auction.infrastructure.messaging.kafka.consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.auction.application.service.AuctionPaymentConfirmService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class OrderConfirmedConsumerTest {

    private static final Instant PAID_AT = Instant.parse("2027-01-02T03:00:00Z");
    private static final Instant OCCURRED_AT = PAID_AT.plusSeconds(90);

    private final AuctionPaymentConfirmService service = mock(AuctionPaymentConfirmService.class);
    private final OrderConfirmedConsumer consumer = new OrderConfirmedConsumer(service, JsonMapper.builder().build());
    private final UUID auctionId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();

    private String message(String payload) {
        return """
                {"eventId": "%s", "eventType": "ORDER_CONFIRMED", "source": "order-service", "aggregateId": "%s",
                 "recipientId": "%s", "occurredAt": "%s", "payload": %s}
                """.formatted(UUID.randomUUID(), orderId, buyerId, OCCURRED_AT, payload);
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }

    @Test
    void 결제_시각은_메시지를_보낸_시각이_아니라_승인_시각으로_판단한다() throws Exception {
        consumer.handle(message("{\"auctionId\": \"%s\", \"paidAt\": \"%s\"}".formatted(auctionId, PAID_AT)));

        verify(service).confirm(eq(auctionId), eq(orderId), eq(buyerId), eq(local(PAID_AT)), any());
    }

    @Test
    void 승인_시각이_없는_옛_메시지는_보낸_시각으로_판단한다() throws Exception {
        consumer.handle(message("{\"auctionId\": \"%s\"}".formatted(auctionId)));

        verify(service).confirm(eq(auctionId), eq(orderId), eq(buyerId), eq(local(OCCURRED_AT)), any());
    }

    @Test
    void 일반_주문의_확정은_처리하지_않는다() throws Exception {
        consumer.handle(message("{\"auctionId\": null, \"paidAt\": \"%s\"}".formatted(PAID_AT)));

        verifyNoInteractions(service);
    }
}
