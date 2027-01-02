package com.goods.order.refund;

import com.goods.order.OrderFixture;
import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.OrderCancelResult;
import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.dto.ReturnInspectResult;
import com.goods.order.application.service.OrderConfirmService;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.RefundStatus;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.enumtype.ReturnRequestStatus;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundRequest;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.infrastructure.kafka.KafkaTopics;
import com.goods.order.infrastructure.kafka.consumer.OrderRefundResultEventConsumer;
import com.goods.order.presentation.dto.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class OrderRefundFlowTest {

    @Autowired private OrderRefundService orderRefundService;
    @Autowired private OrderConfirmService orderConfirmService;
    @Autowired private OrderRefundResultEventConsumer orderRefundResultEventConsumer;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private KafkaTemplate<String, String> kafkaTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private UUID orderId;
    private UUID buyerId;
    private UUID sellerId;
    private UUID orderItemId;

    @BeforeEach
    void setUp() {
        buyerId = UUID.randomUUID();
        sellerId = UUID.randomUUID();
        Order order = OrderFixture.order(buyerId, OrderFixture.product(sellerId, 10_000, 1));
        orderId = order.getOrderId();
        orderItemId = order.getItems().getFirst().getOrderItemId();
        transactionTemplate.executeWithoutResult(status -> {
            Order saved = orderRepository.save(order);
            saved.confirm();
            deliveryRepository.saveAll(saved.prepareDeliveries());
        });
    }

    @Test
    void 환불이_바로_성공하면_주문이_취소되고_취소_이벤트를_남긴다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("SUCCEEDED"));

        // when
        OrderCancelResult result = cancel();

        // then
        assertThat(result.refundStatus()).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(result.refundedAmount()).isEqualByComparingTo("10000");
        assertThat(itemStatus()).isEqualTo("CANCELED");
        assertThat(orderStatus()).isEqualTo("CANCELED");
        assertThat(deliveryStatus()).isEqualTo("CANCELED");
        assertThat(canceledEventCount()).isEqualTo(1);
    }

    @Test
    void 환불_결과를_모르면_주문을_되돌리지_않고_취소_처리_중으로_둔다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("PROCESSING"));

        // when
        OrderCancelResult result = cancel();

        // then
        assertThat(result.refundStatus()).isEqualTo(RefundStatus.PROCESSING);
        assertThat(result.refundedAmount()).isEqualByComparingTo("0");
        assertThat(itemStatus()).isEqualTo("CANCEL_PROCESSING");
        assertThat(canceledEventCount()).isZero();
    }

    @Test
    void 처리_중이던_취소는_환불_성공_이벤트를_여러_번_받아도_한_번만_확정된다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("PROCESSING"));
        cancel();
        String message = resultMessage(refundRequestId(), "SUCCESS");

        // when
        orderRefundResultEventConsumer.consume(message);
        orderRefundResultEventConsumer.consume(message);

        // then
        assertThat(itemStatus()).isEqualTo("CANCELED");
        assertThat(orderStatus()).isEqualTo("CANCELED");
        assertThat(canceledEventCount()).isEqualTo(1);
    }

    @Test
    void 환불_결과_토픽으로_온_메시지를_받아_취소를_확정한다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("PROCESSING"));
        cancel();

        // when
        kafkaTemplate.send(KafkaTopics.ORDER_REFUND_RESULT, orderId.toString(), resultMessage(refundRequestId(), "SUCCESS"));

        // then
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> assertThat(itemStatus()).isEqualTo("CANCELED"));
    }

    @Test
    void 처리_중이던_취소는_환불_실패_이벤트를_받으면_원래_상태로_돌아간다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("PROCESSING"));
        cancel();

        // when
        orderRefundResultEventConsumer.consume(resultMessage(refundRequestId(), "FAILED"));

        // then
        assertThat(itemStatus()).isEqualTo("PREPARING");
        assertThat(orderStatus()).isEqualTo("CONFIRMED");
        assertThat(deliveryStatus()).isEqualTo("PREPARING");
    }

    @Test
    void 환불이_실패하면_오류를_돌려주고_주문은_원래_상태로_돌아간다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("FAILED"));

        // when & then
        assertThatThrownBy(this::cancel)
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.REFUND_FAILED);
        assertThat(itemStatus()).isEqualTo("PREPARING");
        assertThat(orderStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void 환불을_다시_요청하면_처음과_같은_요청_ID를_보낸다() {
        // given
        given(paymentClient.requestRefund(any())).willReturn(response("PROCESSING"), response("SUCCEEDED"));
        cancel();

        // when
        orderRefundService.requestRefund(refundRequestId());

        // then
        ArgumentCaptor<ExternalPaymentRefundRequest> requests = ArgumentCaptor.forClass(ExternalPaymentRefundRequest.class);
        verify(paymentClient, times(2)).requestRefund(requests.capture());
        assertThat(requests.getAllValues()).extracting(ExternalPaymentRefundRequest::orderCancelRequestId)
                .containsOnly(refundRequestId());
        assertThat(itemStatus()).isEqualTo("CANCELED");
    }

    @Test
    void 반품_환불_결과를_모르면_처리_중으로_두고_성공_이벤트로_완료한다() {
        // given
        UUID returnRequestId = receivedReturnRequestId();
        given(paymentClient.requestSellerRefund(any())).willReturn(response("PROCESSING"));

        // when
        ReturnInspectResult result = passInspection(returnRequestId);
        String statusBeforeEvent = returnStatus(returnRequestId);
        orderRefundResultEventConsumer.consume(resultMessage(refundRequestId(), "SUCCESS"));

        // then
        assertThat(result.status()).isEqualTo(ReturnRequestStatus.REFUND_PROCESSING);
        assertThat(statusBeforeEvent).isEqualTo("REFUND_PROCESSING");
        assertThat(returnStatus(returnRequestId)).isEqualTo("COMPLETED");
        assertThat(itemStatus()).isEqualTo("CANCELED");
        assertThat(canceledEventCount()).isEqualTo(1);
    }

    @Test
    void 반품_환불이_실패한_뒤_다시_검수하면_새_요청_ID로_환불할_수_있다() {
        // given
        UUID returnRequestId = receivedReturnRequestId();
        given(paymentClient.requestSellerRefund(any()))
                .willReturn(response("FAILED"), response("SUCCEEDED"));
        assertThatThrownBy(() -> passInspection(returnRequestId)).isInstanceOf(CustomException.class);
        UUID failedRequestId = refundRequestId();

        // when
        ReturnInspectResult result = passInspection(returnRequestId);

        // then
        assertThat(result.status()).isEqualTo(ReturnRequestStatus.COMPLETED);
        assertThat(refundRequestId()).isNotEqualTo(failedRequestId);
    }

    @Test
    void 검수에_불합격하면_환불_없이_반품이_반려된다() {
        // given
        UUID returnRequestId = receivedReturnRequestId();
        ReturnInspectCommand command = new ReturnInspectCommand(InspectionResult.FAIL, null, "사용 흔적");

        // when
        ReturnInspectResult result = orderRefundService.inspectReturn(returnRequestId, sellerId, command);

        // then
        assertThat(result.status()).isEqualTo(ReturnRequestStatus.FAILED);
        assertThat(result.refundedAmount()).isEqualByComparingTo("0");
        assertThat(returnStatus(returnRequestId)).isEqualTo("FAILED");
        assertThat(itemStatus()).isEqualTo("DELIVERED");
        verifyNoInteractions(paymentClient);
    }

    @Test
    void 다른_처리가_주문을_잠근_동안_구매_확정은_기다린다() {
        // given
        CompletableFuture<Void> confirmation = transactionTemplate.execute(status -> {
            orderRepository.findByOrderIdForUpdate(orderId);

            // when
            CompletableFuture<Void> waiting = CompletableFuture.runAsync(() -> orderConfirmService.confirm(orderId, buyerId));

            // then
            assertThatThrownBy(() -> waiting.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            return waiting;
        });
        assertThatThrownBy(() -> confirmation.get(5, TimeUnit.SECONDS))
                .cause()
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_CANNOT_CONFIRM);
    }

    private OrderCancelResult cancel() {
        return orderRefundService.cancelOrder(orderId, buyerId, claimCommand());
    }

    private OrderCancelCommand claimCommand() {
        return new OrderCancelCommand(List.of(new ClaimItemCommand(orderItemId, "단순 변심", null)), RequesterType.BUYER, null);
    }

    private ReturnInspectResult passInspection(UUID returnRequestId) {
        return orderRefundService.inspectReturn(returnRequestId, sellerId,
                new ReturnInspectCommand(InspectionResult.PASS, ResponsibilityType.SELLER, null));
    }

    private UUID receivedReturnRequestId() {
        jdbcTemplate.update("UPDATE order_service.order_items SET order_item_status = 'DELIVERED' WHERE order_item_id = ?", orderItemId);
        jdbcTemplate.update("UPDATE order_service.orders SET order_status = 'DELIVERED' WHERE order_id = ?", orderId);
        cancel();
        jdbcTemplate.update("UPDATE order_service.return_requests SET status = 'RECEIVED' WHERE order_item_id = ?", orderItemId);
        return jdbcTemplate.queryForObject(
                "SELECT return_request_id FROM order_service.return_requests WHERE order_item_id = ?", UUID.class, orderItemId);
    }

    private ApiResponse<PaymentRefundResultResponse> response(String refundStatus) {
        return ApiResponse.success(new PaymentRefundResultResponse(
                orderId, BigDecimal.valueOf(10_000), refundStatus, LocalDateTime.of(2026, 1, 1, 12, 0)));
    }

    private String resultMessage(UUID refundRequestId, String status) {
        return """
                {"eventId": "%s", "eventType": "ORDER_REFUND_RESULT", "source": "payment-service",
                 "payload": {"eventId": "%s", "refundId": "%s", "orderId": "%s", "orderCancelRequestId": "%s",
                             "orderItemIds": ["%s"], "totalRefundAmount": 10000, "status": "%s",
                             "reasonCode": null, "occurredAt": "2026-01-01T03:00:00Z"}}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), orderId, refundRequestId, orderItemId, status);
    }

    private UUID refundRequestId() {
        return jdbcTemplate.queryForObject(
                "SELECT refund_request_id FROM order_service.claims WHERE order_item_id = ?", UUID.class, orderItemId);
    }

    private String itemStatus() {
        return jdbcTemplate.queryForObject(
                "SELECT order_item_status FROM order_service.order_items WHERE order_item_id = ?", String.class, orderItemId);
    }

    private String orderStatus() {
        return jdbcTemplate.queryForObject("SELECT order_status FROM order_service.orders WHERE order_id = ?", String.class, orderId);
    }

    private String deliveryStatus() {
        return jdbcTemplate.queryForObject(
                "SELECT delivery_status FROM order_service.deliveries WHERE order_item_id = ?", String.class, orderItemId);
    }

    private String returnStatus(UUID returnRequestId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM order_service.return_requests WHERE return_request_id = ?", String.class, returnRequestId);
    }

    private int canceledEventCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_service.outbox_events WHERE topic = 'order.canceled' AND payload LIKE ?",
                Integer.class, "%" + orderId + "%");
    }
}
