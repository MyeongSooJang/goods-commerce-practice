package com.goods.order.refund;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.OrderFixture;
import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundLineRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundRequest;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.infrastructure.kafka.consumer.OrderRefundResultEventConsumer;
import com.goods.order.infrastructure.kafka.consumer.PaymentEventConsumer;
import com.goods.order.infrastructure.kafka.event.PaymentResultEvent;
import com.goods.order.presentation.dto.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class UnacceptedPaymentRefundFlowTest {

    private static final LocalDateTime PAYMENT_DUE_AT = LocalDateTime.of(2026, 1, 1, 12, 0);
    private static final Instant DUE_INSTANT = PAYMENT_DUE_AT.atZone(ZoneId.systemDefault()).toInstant();

    @Autowired private PaymentEventConsumer paymentEventConsumer;
    @Autowired private OrderRefundResultEventConsumer orderRefundResultEventConsumer;
    @Autowired private OrderRefundService orderRefundService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JsonMapper jsonMapper;
    @MockitoBean private PaymentClient paymentClient;

    private final UUID buyerId = UUID.randomUUID();

    @Test
    void 취소된_일반_주문에_결제_성공이_오면_전액을_환불하고_배송과_알림은_만들지_않는다() {
        // given
        Order order = canceledOrder();
        givenRefundStatus(order, "SUCCEEDED");

        // when
        receiveSuccess(order, DUE_INSTANT);

        // then
        ExternalPaymentRefundRequest request = sentRefundRequest();
        assertThat(request.orderId()).isEqualTo(order.getOrderId());
        assertThat(request.buyerMemberId()).isEqualTo(buyerId);
        assertThat(request.refundType()).isEqualTo(PaymentRefundType.FULL);
        assertThat(request.reason()).isNotBlank();
        assertThat(request.items()).extracting(ExternalPaymentRefundLineRequest::refundAmount)
                .containsExactlyInAnyOrder(new BigDecimal("10000"), new BigDecimal("10000"));
        assertThat(claimStatuses(order)).containsExactly("COMPLETED", "COMPLETED");
        assertCanceledWithoutEvents(order);
    }

    @Test
    void 결제_기한을_넘겨_승인된_낙찰_주문은_취소하고_환불한다() {
        // given
        Order order = savedAuctionOrder();
        givenRefundStatus(order, "SUCCEEDED");

        // when
        receiveSuccess(order, DUE_INSTANT.plusSeconds(1));

        // then
        assertThat(claimStatuses(order)).containsExactly("COMPLETED");
        assertCanceledWithoutEvents(order);
    }

    @Test
    void 처리가_늦어도_기한에_맞춰_승인됐으면_주문을_확정하고_승인_시각을_알린다() {
        // given
        Order order = savedAuctionOrder();

        // when
        receiveSuccess(order, DUE_INSTANT);

        // then
        assertThat(orderStatus(order)).isEqualTo("CONFIRMED");
        assertThat(deliveryCount(order)).isEqualTo(1);
        String payload = jdbcTemplate.queryForObject(
                "SELECT payload FROM order_service.outbox_events WHERE topic = 'order.confirmed' AND aggregate_id = ?",
                String.class, order.getOrderId().toString());
        assertThat(jsonMapper.readTree(payload).path("payload").path("paidAt").asString()).isEqualTo(DUE_INSTANT.toString());
        verifyNoInteractions(paymentClient);
    }

    @Test
    void 승인_시각이_없는_메시지는_처리_시각으로_기한을_판단한다() {
        // given
        Order order = savedAuctionOrder();
        givenRefundStatus(order, "SUCCEEDED");

        // when
        receive(order, "SUCCESS", null);

        // then
        assertThat(claimStatuses(order)).containsExactly("COMPLETED");
        assertCanceledWithoutEvents(order);
    }

    @Test
    void 확정된_주문에_같은_결제_성공이_다시_와도_환불하지_않는다() {
        // given
        Order order = savedAuctionOrder();
        receiveSuccess(order, DUE_INSTANT);

        // when
        receiveSuccess(order, DUE_INSTANT);

        // then
        assertThat(orderStatus(order)).isEqualTo("CONFIRMED");
        assertThat(deliveryCount(order)).isEqualTo(1);
        assertThat(eventCount(order, "order.confirmed")).isEqualTo(1);
        verifyNoInteractions(paymentClient);
    }

    @Test
    void 같은_결제_성공이_두_번_와도_환불은_한_번만_요청한다() {
        // given
        Order order = canceledOrder();
        givenRefundStatus(order, "PROCESSING");

        // when
        receiveSuccess(order, DUE_INSTANT);
        receiveSuccess(order, DUE_INSTANT);

        // then
        verify(paymentClient, times(1)).requestRefund(any());
        assertThat(claimStatuses(order)).containsExactly("REFUND_PROCESSING", "REFUND_PROCESSING");
    }

    @Test
    void 결제한_뒤_취소해_환불받은_주문에_결제_성공이_다시_와도_또_환불하지_않는다() {
        // given
        Order order = savedAuctionOrder();
        receiveSuccess(order, DUE_INSTANT);
        givenRefundStatus(order, "SUCCEEDED");
        UUID orderItemId = order.getItems().getFirst().getOrderItemId();
        orderRefundService.cancelOrder(order.getOrderId(), buyerId, new OrderCancelCommand(
                List.of(new ClaimItemCommand(orderItemId, "단순 변심", null)), RequesterType.BUYER, true));

        // when
        receiveSuccess(order, DUE_INSTANT);

        // then
        assertThat(orderStatus(order)).isEqualTo("CANCELED");
        verify(paymentClient, times(1)).requestRefund(any());
    }

    @Test
    void 환불_호출이_실패하면_요청이_남아_재시도_대상이_되고_같은_요청_ID로_다시_보낸다() {
        // given
        Order order = canceledOrder();
        given(paymentClient.requestRefund(any()))
                .willThrow(new IllegalStateException("연결 실패"))
                .willReturn(response(order, "SUCCEEDED"));
        receiveSuccess(order, DUE_INSTANT);
        UUID refundRequestId = refundRequestId(order);
        assertThat(claimStatuses(order)).containsExactly("REFUND_PROCESSING", "REFUND_PROCESSING");
        assertThat(claimRepository.findRefundRequestIdsProcessingBefore(LocalDateTime.now().plusMinutes(1)))
                .contains(refundRequestId);

        // when
        orderRefundService.requestRefund(refundRequestId);

        // then
        ArgumentCaptor<ExternalPaymentRefundRequest> requests = ArgumentCaptor.forClass(ExternalPaymentRefundRequest.class);
        verify(paymentClient, times(2)).requestRefund(requests.capture());
        assertThat(requests.getAllValues())
                .extracting(ExternalPaymentRefundRequest::orderCancelRequestId)
                .containsOnly(refundRequestId);
        assertThat(claimStatuses(order)).containsExactly("COMPLETED", "COMPLETED");
    }

    @Test
    void 환불_요청을_저장한_뒤_트랜잭션_밖에서_payment를_호출한다() {
        // given
        Order order = canceledOrder();
        AtomicBoolean transactionActive = new AtomicBoolean(true);
        given(paymentClient.requestRefund(any())).willAnswer(invocation -> {
            transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());
            return response(order, "SUCCEEDED");
        });

        // when
        receiveSuccess(order, DUE_INSTANT);

        // then
        assertThat(transactionActive).isFalse();
    }

    @Test
    void 처리_중이던_환불의_성공_메시지를_받으면_취소_알림_없이_완료한다() {
        // given
        Order order = canceledOrder();
        givenRefundStatus(order, "PROCESSING");
        receiveSuccess(order, DUE_INSTANT);

        // when
        orderRefundResultEventConsumer.consume(refundResultMessage(order, "SUCCESS"));

        // then
        assertThat(claimStatuses(order)).containsExactly("COMPLETED", "COMPLETED");
        assertCanceledWithoutEvents(order);
    }

    @Test
    void 처리_중이던_환불의_실패_메시지를_받아도_취소된_주문은_되살아나지_않는다() {
        // given
        Order order = canceledOrder();
        givenRefundStatus(order, "PROCESSING");
        receiveSuccess(order, DUE_INSTANT);

        // when
        orderRefundResultEventConsumer.consume(refundResultMessage(order, "FAILED"));

        // then
        assertThat(claimStatuses(order)).containsExactly("REJECTED", "REJECTED");
        assertCanceledWithoutEvents(order);
    }

    @Test
    void payment가_스스로_취소한_결제의_실패_메시지는_다시_환불하지_않는다() {
        // given
        Order order = canceledOrder();

        // when
        receive(order, "FAILED", "\"" + DUE_INSTANT + "\"");

        // then
        assertThat(claimStatuses(order)).isEmpty();
        verifyNoInteractions(paymentClient);
    }

    @Test
    void 낙찰을_잃은_주문의_기한_안_결제는_환불하고_경매에_알린다() {
        // given
        Order order = savedLostWinOrder(PAYMENT_DUE_AT);
        givenRefundStatus(order, "SUCCEEDED");

        // when
        receiveSuccess(order, DUE_INSTANT);

        // then
        assertThat(claimStatuses(order)).containsExactly("COMPLETED");
        JsonNode message = lostWinMessage(order);
        assertThat(message.path("recipientId").asString()).isEqualTo(buyerId.toString());
        assertThat(message.path("payload").path("auctionId").asString()).isEqualTo(order.getAuctionId().toString());
        assertThat(message.path("payload").path("paidAt").asString()).isEqualTo(DUE_INSTANT.toString());
        assertThat(eventCount(order, "%")).isEqualTo(1);
    }

    @Test
    void payment가_스스로_취소한_기한_안_결제도_다시_환불하지_않고_경매에_알린다() {
        // given
        Order order = savedLostWinOrder(PAYMENT_DUE_AT);

        // when
        receive(order, "FAILED", "\"" + DUE_INSTANT + "\"");

        // then
        assertThat(lostWinMessage(order).path("payload").path("paidAt").asString()).isEqualTo(DUE_INSTANT.toString());
        assertThat(claimStatuses(order)).isEmpty();
        verifyNoInteractions(paymentClient);
    }

    @Test
    void 승인되지_않은_결제_실패는_기한이_남았어도_경매에_알리지_않는다() {
        // given
        Order order = savedLostWinOrder(LocalDateTime.of(2099, 1, 1, 12, 0));

        // when
        receive(order, "FAILED", null);

        // then
        assertCanceledWithoutEvents(order);
    }

    private Order savedLostWinOrder(LocalDateTime paymentDueAt) {
        Order order = auctionOrder(paymentDueAt);
        order.cancelByLostWin(PAYMENT_DUE_AT);
        return save(order);
    }

    private JsonNode lostWinMessage(Order order) {
        return jsonMapper.readTree(jdbcTemplate.queryForObject(
                "SELECT payload FROM order_service.outbox_events WHERE topic = 'order.lost-win-payment-refunded' AND aggregate_id = ?",
                String.class, order.getOrderId().toString()));
    }

    private Order canceledOrder() {
        Order order = OrderFixture.order(buyerId,
                                         OrderFixture.product(UUID.randomUUID(), 10_000, 1),
                                         OrderFixture.product(UUID.randomUUID(), 5_000, 2));
        order.cancelByPaymentFailure(PAYMENT_DUE_AT);
        return save(order);
    }

    private Order savedAuctionOrder() {
        return save(auctionOrder(PAYMENT_DUE_AT));
    }

    private Order auctionOrder(LocalDateTime paymentDueAt) {
        Order order = Order.createForAuction(UUID.randomUUID().toString().substring(0, 14),
                                             UUID.randomUUID(),
                                             buyerId,
                                             "낙찰 상품",
                                             null,
                                             paymentDueAt);
        order.addItem(UUID.randomUUID(), UUID.randomUUID(), "낙찰 상품", new BigDecimal("90000"), 1, null);
        return order;
    }

    private Order save(Order order) {
        transactionTemplate.executeWithoutResult(status -> orderRepository.save(order));
        return order;
    }

    private void receiveSuccess(Order order, Instant approvedAt) {
        receive(order, "SUCCESS", "\"" + approvedAt + "\"");
    }

    private void receive(Order order, String status, String approvedAt) {
        String message = """
                {"eventId": "%s", "eventType": "CARD_CONFIRM_RESULT", "source": "payment-service",
                 "payload": {"orderId": "%s", "status": "%s", "fail_reason": null, "approvedAt": %s}}
                """.formatted(UUID.randomUUID(), order.getOrderId(), status, approvedAt);
        EventEnvelope<PaymentResultEvent> envelope = jsonMapper.readValue(message, new TypeReference<>() {});
        paymentEventConsumer.consume(envelope);
    }

    private void givenRefundStatus(Order order, String refundStatus) {
        given(paymentClient.requestRefund(any())).willReturn(response(order, refundStatus));
    }

    private ApiResponse<PaymentRefundResultResponse> response(Order order, String refundStatus) {
        return ApiResponse.success(new PaymentRefundResultResponse(
                order.getOrderId(), order.getTotalPrice(), refundStatus, PAYMENT_DUE_AT));
    }

    private String refundResultMessage(Order order, String status) {
        return """
                {"eventId": "%s", "eventType": "ORDER_REFUND_RESULT", "source": "payment-service",
                 "payload": {"orderId": "%s", "orderCancelRequestId": "%s", "totalRefundAmount": 20000,
                             "status": "%s", "occurredAt": "2026-01-01T03:00:00Z"}}
                """.formatted(UUID.randomUUID(), order.getOrderId(), refundRequestId(order), status);
    }

    private ExternalPaymentRefundRequest sentRefundRequest() {
        ArgumentCaptor<ExternalPaymentRefundRequest> request = ArgumentCaptor.forClass(ExternalPaymentRefundRequest.class);
        verify(paymentClient).requestRefund(request.capture());
        return request.getValue();
    }

    private void assertCanceledWithoutEvents(Order order) {
        assertThat(orderStatus(order)).isEqualTo("CANCELED");
        assertThat(itemStatuses(order)).containsOnly("CANCELED");
        assertThat(deliveryCount(order)).isZero();
        assertThat(eventCount(order, "%")).isZero();
    }

    private UUID refundRequestId(Order order) {
        return jdbcTemplate.queryForObject("""
                SELECT DISTINCT c.refund_request_id FROM order_service.claims c
                JOIN order_service.order_items i ON i.order_item_id = c.order_item_id WHERE i.order_id = ?
                """, UUID.class, order.getOrderId());
    }

    private List<String> claimStatuses(Order order) {
        return jdbcTemplate.queryForList("""
                SELECT c.status FROM order_service.claims c
                JOIN order_service.order_items i ON i.order_item_id = c.order_item_id WHERE i.order_id = ?
                """, String.class, order.getOrderId());
    }

    private String orderStatus(Order order) {
        return jdbcTemplate.queryForObject(
                "SELECT order_status FROM order_service.orders WHERE order_id = ?", String.class, order.getOrderId());
    }

    private List<String> itemStatuses(Order order) {
        return jdbcTemplate.queryForList(
                "SELECT order_item_status FROM order_service.order_items WHERE order_id = ?", String.class, order.getOrderId());
    }

    private int deliveryCount(Order order) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM order_service.deliveries d
                JOIN order_service.order_items i ON i.order_item_id = d.order_item_id WHERE i.order_id = ?
                """, Integer.class, order.getOrderId());
    }

    private int eventCount(Order order, String topic) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_service.outbox_events WHERE topic LIKE ? AND aggregate_id = ?",
                Integer.class, topic, order.getOrderId().toString());
    }
}
