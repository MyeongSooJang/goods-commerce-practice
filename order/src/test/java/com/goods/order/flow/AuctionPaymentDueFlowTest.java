package com.goods.order.flow;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.kafka.consumer.AuctionEventConsumer;
import com.goods.order.infrastructure.kafka.event.AuctionWonEvent;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class AuctionPaymentDueFlowTest {

    @Autowired private AuctionEventConsumer auctionEventConsumer;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderSearchService orderSearchService;
    @Autowired private EntityManager entityManager;
    @Autowired private JsonMapper jsonMapper;
    @MockitoBean private PaymentClient paymentClient;

    @Test
    void 낙찰_메시지의_결제_기한이_지나면_카드_결제_검증을_거절한다() {
        // given
        UUID auctionId = UUID.randomUUID();
        auctionEventConsumer.consume(wonMessage(auctionId, "2026-01-01T12:00:00"));
        entityManager.flush();
        entityManager.clear();

        // when
        Order order = orderRepository.findByAuctionId(auctionId).orElseThrow();

        // then
        assertThat(order.getPaymentDueAt()).isEqualTo(LocalDateTime.of(2026, 1, 1, 12, 0));
        assertThatThrownBy(() -> orderSearchService.getPaymentValidation(order.getOrderId(), 90_000))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_PAYMENT_OVERDUE);
    }

    @Test
    void 소수점_자리가_붙은_낙찰_금액도_원_단위_주문_금액으로_저장한다() {
        // given
        UUID auctionId = UUID.randomUUID();

        // when
        auctionEventConsumer.consume(wonMessage(auctionId, "2026-01-01T12:00:00"));
        entityManager.flush();
        entityManager.clear();

        // then
        Order order = orderRepository.findByAuctionId(auctionId).orElseThrow();
        assertThat(order.getTotalPrice()).isEqualTo(new Money(90_000));
    }

    private EventEnvelope<AuctionWonEvent> wonMessage(UUID auctionId, String paymentDueAt) {
        String message = """
                {"eventId": "%s", "eventType": "AUCTION_WON", "aggregateId": "%s", "recipientId": "%s",
                 "payload": {"auctionTitle": "낙찰 상품", "finalPrice": 100000.00, "orderPrice": 90000.00,
                             "productId": "%s", "sellerId": "%s", "paymentDueAt": "%s"}}
                """.formatted(UUID.randomUUID(), auctionId, UUID.randomUUID(),
                              UUID.randomUUID(), UUID.randomUUID(), paymentDueAt);
        return jsonMapper.readValue(message, new TypeReference<>() {});
    }
}
