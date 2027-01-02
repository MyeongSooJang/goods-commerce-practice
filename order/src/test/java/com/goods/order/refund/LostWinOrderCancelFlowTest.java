package com.goods.order.refund;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundRequest;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.infrastructure.kafka.consumer.PaidOrderCancelRequestedEventConsumer;
import com.goods.order.presentation.dto.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class LostWinOrderCancelFlowTest {

    private static final LocalDateTime PAYMENT_DUE_AT = LocalDateTime.of(2026, 1, 1, 12, 0);

    @Autowired private PaidOrderCancelRequestedEventConsumer paidOrderCancelRequestedEventConsumer;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private final UUID buyerId = UUID.randomUUID();

    @Test
    void 낙찰을_잃은_결제_완료_주문은_배송까지_취소하고_재고_복원_없이_전액_환불한다() {
        // given
        Order order = savedPaidOrder();
        givenRefundSucceeded(order);

        // when
        paidOrderCancelRequestedEventConsumer.consume(cancelMessage(order.getOrderId()));

        // then
        verify(paymentClient).requestRefund(fullRefundOf(order));
        assertThat(statuses(order)).isEqualTo("CANCELED/CANCELED/CANCELED");
        assertThat(claimStatus(order)).isEqualTo("PAYMENT_REFUND/COMPLETED");
        assertThat(eventCount(order)).isZero();
    }

    @Test
    void 같은_취소_요청이_두_번_와도_환불은_한_번만_요청한다() {
        // given
        Order order = savedPaidOrder();
        givenRefundSucceeded(order);

        // when
        paidOrderCancelRequestedEventConsumer.consume(cancelMessage(order.getOrderId()));
        paidOrderCancelRequestedEventConsumer.consume(cancelMessage(order.getOrderId()));

        // then
        verify(paymentClient, times(1)).requestRefund(fullRefundOf(order));
        assertThat(claimStatus(order)).isEqualTo("PAYMENT_REFUND/COMPLETED");
    }

    @Test
    void 배송이_출발한_주문은_취소하거나_환불하지_않는다() {
        // given
        Order order = savedPaidOrder();
        transactionTemplate.executeWithoutResult(status -> deliveryRepository
                .findByOrderItemId(order.getItems().getFirst().getOrderItemId())
                .orElseThrow()
                .getOrderItem()
                .startShip());

        // when
        paidOrderCancelRequestedEventConsumer.consume(cancelMessage(order.getOrderId()));

        // then
        assertThat(statuses(order)).isEqualTo("SHIPPING/SHIPPING/PREPARING");
        assertThat(claimCount(order)).isZero();
        verify(paymentClient, never()).requestRefund(fullRefundOf(order));
    }

    @Test
    void 없는_주문의_취소_요청은_주문_없음으로_거절한다() {
        assertThatThrownBy(() -> paidOrderCancelRequestedEventConsumer.consume(cancelMessage(UUID.randomUUID())))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_NOT_FOUND);
    }

    private Order savedPaidOrder() {
        Order order = Order.createForAuction(UUID.randomUUID().toString().substring(0, 14),
                                             UUID.randomUUID(),
                                             buyerId,
                                             "낙찰 상품",
                                             null,
                                             PAYMENT_DUE_AT);
        order.addItem(UUID.randomUUID(), UUID.randomUUID(), "낙찰 상품", new Money(90_000), 1, null);
        order.confirm();
        List<Delivery> deliveries = order.prepareDeliveries();
        transactionTemplate.executeWithoutResult(status -> {
            orderRepository.save(order);
            deliveryRepository.saveAll(deliveries);
        });
        return order;
    }

    private void givenRefundSucceeded(Order order) {
        given(paymentClient.requestRefund(any())).willReturn(ApiResponse.success(new PaymentRefundResultResponse(
                order.getOrderId(), order.getTotalPrice().amount(), "SUCCEEDED", PAYMENT_DUE_AT)));
    }

    private ExternalPaymentRefundRequest fullRefundOf(Order order) {
        return argThat(request -> request != null
                && request.orderId().equals(order.getOrderId())
                && request.refundType() == PaymentRefundType.FULL);
    }

    private String cancelMessage(UUID orderId) {
        return """
                {"eventId": "%s", "eventType": "PAID_ORDER_CANCEL_REQUESTED", "source": "auction-service",
                 "payload": {"auctionId": "%s", "orderId": "%s", "buyerId": "%s"}}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), orderId, buyerId);
    }

    private String statuses(Order order) {
        return jdbcTemplate.queryForObject("""
                SELECT o.order_status || '/' || i.order_item_status || '/' || d.delivery_status
                FROM order_service.orders o
                JOIN order_service.order_items i ON i.order_id = o.order_id
                JOIN order_service.deliveries d ON d.order_item_id = i.order_item_id
                WHERE o.order_id = ?
                """, String.class, order.getOrderId());
    }

    private String claimStatus(Order order) {
        return jdbcTemplate.queryForObject("""
                SELECT c.type || '/' || c.status FROM order_service.claims c
                JOIN order_service.order_items i ON i.order_item_id = c.order_item_id WHERE i.order_id = ?
                """, String.class, order.getOrderId());
    }

    private int claimCount(Order order) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM order_service.claims c
                JOIN order_service.order_items i ON i.order_item_id = c.order_item_id WHERE i.order_id = ?
                """, Integer.class, order.getOrderId());
    }

    private int eventCount(Order order) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_service.outbox_events WHERE aggregate_id = ?",
                Integer.class, order.getOrderId().toString());
    }
}
