package com.goods.order.flow;

import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.kafka.consumer.AuctionEventConsumer;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;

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
    void 낙찰_메시지의_주문_금액을_주문_금액으로_저장한다() {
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

    @ParameterizedTest
    @ValueSource(strings = {"90000.5", "90000.00"})
    void 낙찰_메시지의_금액에_소수점이_있으면_주문을_만들지_않는다(String orderPrice) {
        // given
        UUID auctionId = UUID.randomUUID();

        // when & then
        assertThatThrownBy(() -> auctionEventConsumer.consume(wonMessage(auctionId, "2026-01-01T12:00:00", orderPrice)))
                .isInstanceOf(JacksonException.class);
        assertThat(orderRepository.findByAuctionId(auctionId)).isEmpty();
    }

    private String wonMessage(UUID auctionId, String paymentDueAt) {
        return wonMessage(auctionId, paymentDueAt, "90000");
    }

    private String wonMessage(UUID auctionId, String paymentDueAt, String orderPrice) {
        return """
                {"eventId": "%s", "eventType": "AUCTION_WON", "aggregateId": "%s", "recipientId": "%s",
                 "payload": {"auctionTitle": "낙찰 상품", "finalPrice": 100000, "orderPrice": %s,
                             "productId": "%s", "sellerId": "%s", "paymentDueAt": "%s"}}
                """.formatted(UUID.randomUUID(), auctionId, UUID.randomUUID(), orderPrice,
                              UUID.randomUUID(), UUID.randomUUID(), paymentDueAt);
    }
}
