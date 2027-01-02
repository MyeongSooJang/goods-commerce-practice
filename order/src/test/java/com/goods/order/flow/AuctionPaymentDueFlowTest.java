package com.goods.order.flow;

import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.ParameterizedTest;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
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

    private final UUID auctionId = UUID.randomUUID();
    private final UUID winnerId = UUID.randomUUID();
    private final UUID secondId = UUID.randomUUID();

    @Test
    void 낙찰_메시지의_결제_기한이_지나면_카드_결제_검증을_거절한다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2026-01-01T12:00:00"));
        entityManager.flush();
        entityManager.clear();

        // when
        Order order = findOrder(winnerId);

        // then
        assertThat(order.getPaymentDueAt()).isEqualTo(LocalDateTime.of(2026, 1, 1, 12, 0));
        assertThatThrownBy(() -> orderSearchService.getPaymentValidation(order.getOrderId(), 90_000))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_PAYMENT_OVERDUE);
    }

    @Test
    void 이위에게_넘어가면_일위_주문은_취소로_남고_이위의_금액과_기한으로_주문이_생긴다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2099-01-01T12:00:00"));

        // when
        auctionEventConsumer.consumeSecondWon(message("AUCTION_SECOND_WON", auctionId, secondId, 95000, "2099-01-02T12:01:00"));
        entityManager.flush();
        entityManager.clear();

        // then
        Order winnerOrder = findOrder(winnerId);
        Order secondOrder = findOrder(secondId);
        assertThat(winnerOrder.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(winnerOrder.getItems()).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.CANCELED);
        assertThat(secondOrder.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(secondOrder.getTotalPrice()).isEqualTo(new Money(95_000));
        assertThat(secondOrder.getPaymentDueAt()).isEqualTo(LocalDateTime.of(2099, 1, 2, 12, 1));
    }

    @Test
    void 이위에게_넘어간_뒤에는_기한이_남았어도_일위는_결제할_수_없다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2099-01-01T12:00:00"));
        auctionEventConsumer.consumeSecondWon(message("AUCTION_SECOND_WON", auctionId, secondId, 95000, "2099-01-02T12:01:00"));
        entityManager.flush();
        entityManager.clear();

        // when & then
        UUID winnerOrderId = findOrder(winnerId).getOrderId();
        assertThatThrownBy(() -> orderSearchService.getPaymentValidation(winnerOrderId, 90_000))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
    }

    @Test
    void 같은_승계_메시지가_두_번_와도_이위_주문은_하나이고_취소되지_않는다() {
        // given
        String message = message("AUCTION_SECOND_WON", auctionId, secondId, 95000, "2099-01-02T12:01:00");

        // when
        auctionEventConsumer.consumeSecondWon(message);
        auctionEventConsumer.consumeSecondWon(message);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(orderRepository.findAllByAuctionIdForUpdate(auctionId))
                .singleElement()
                .extracting(Order::getStatus)
                .isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void 승계보다_늦게_도착한_일위_낙찰_메시지로는_주문을_만들지_않는다() {
        // given
        auctionEventConsumer.consumeSecondWon(message("AUCTION_SECOND_WON", auctionId, secondId, 95000, "2099-01-02T12:01:00"));

        // when
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2099-01-01T12:00:00"));

        // then
        assertThat(orderRepository.existsByAuctionIdAndBuyerId(auctionId, winnerId)).isFalse();
    }

    @Test
    void 이위도_사지_않아_유찰되면_이위_주문도_취소로_남는다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2099-01-01T12:00:00"));
        auctionEventConsumer.consumeSecondWon(message("AUCTION_SECOND_WON", auctionId, secondId, 95000, "2099-01-02T12:01:00"));

        // when
        auctionEventConsumer.consumeClosed(closedMessage("AUCTION_CLOSED_UNSOLD"));
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(orderRepository.findAllByAuctionIdForUpdate(auctionId))
                .hasSize(2)
                .extracting(Order::getStatus)
                .containsOnly(OrderStatus.CANCELED);
    }

    @Test
    void 낙찰로_마감된_메시지는_낙찰자_주문을_취소하지_않는다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2099-01-01T12:00:00"));

        // when
        auctionEventConsumer.consumeClosed(closedMessage("AUCTION_CLOSED_SOLD"));

        // then
        assertThat(findOrder(winnerId).getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void 같은_경매에서_같은_구매자의_주문은_두_건_저장되지_않는다() {
        // given
        orderRepository.save(auctionOrder("20990101000001"));
        entityManager.flush();

        // when & then
        orderRepository.save(auctionOrder("20990101000002"));
        assertThatThrownBy(entityManager::flush).hasMessageContaining("uq_orders_auction_buyer");
    }

    @ParameterizedTest(name = "낙찰가 {0}, 결제 금액 {1}")
    @CsvSource({"100000, 90000.5", "100000, 90000.00", "100000.5, 90000", "100000.00, 90000"})
    void 낙찰_메시지의_금액에_소수점이_있으면_주문을_만들지_않는다(String finalPrice, String orderPrice) {
        // given
        String message = message("AUCTION_WON", auctionId, winnerId, finalPrice, orderPrice, "2099-01-01T12:00:00");

        // when & then
        assertThatThrownBy(() -> auctionEventConsumer.consumeWon(message)).isInstanceOf(JacksonException.class);
        assertThat(orderRepository.existsByAuctionId(auctionId)).isFalse();
    }

    @Test
    void 승계_메시지의_금액에_소수점이_있으면_일위_주문을_취소하지_않는다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", auctionId, winnerId, 90000, "2099-01-01T12:00:00"));
        String message = message("AUCTION_SECOND_WON", auctionId, secondId, "95000", "95000.00", "2099-01-02T12:01:00");

        // when & then
        assertThatThrownBy(() -> auctionEventConsumer.consumeSecondWon(message)).isInstanceOf(JacksonException.class);
        assertThat(findOrder(winnerId).getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    private Order auctionOrder(String orderNumber) {
        return Order.createForAuction(orderNumber,
                                      auctionId,
                                      winnerId,
                                      "낙찰 상품",
                                      null,
                                      LocalDateTime.of(2099, 1, 1, 12, 0));
    }

    private String closedMessage(String eventType) {
        return """
                {"eventId": "%s", "eventType": "%s", "aggregateId": "%s", "recipientId": "%s",
                 "payload": {"auctionTitle": "낙찰 상품", "productId": "%s"}}
                """.formatted(UUID.randomUUID(), eventType, auctionId, UUID.randomUUID(), UUID.randomUUID());
    }

    private Order findOrder(UUID buyerId) {
        return orderRepository.findAllByAuctionIdForUpdate(auctionId).stream()
                .filter(order -> order.getBuyerId().equals(buyerId))
                .findFirst()
                .orElseThrow();
    }

    private String message(String eventType,
                           UUID auctionId,
                           UUID buyerId,
                           int orderPrice,
                           String paymentDueAt)
    {
        return message(eventType, auctionId, buyerId, "100000", String.valueOf(orderPrice), paymentDueAt);
    }

    private String message(String eventType,
                           UUID auctionId,
                           UUID buyerId,
                           String finalPrice,
                           String orderPrice,
                           String paymentDueAt)
    {
        return """
                {"eventId": "%s", "eventType": "%s", "aggregateId": "%s", "recipientId": "%s",
                 "payload": {"auctionTitle": "낙찰 상품", "finalPrice": %s, "orderPrice": %s,
                             "productId": "%s", "sellerId": "%s", "paymentDueAt": "%s"}}
                """.formatted(UUID.randomUUID(), eventType, auctionId, buyerId, finalPrice, orderPrice,
                              UUID.randomUUID(), UUID.randomUUID(), paymentDueAt);
    }
}
