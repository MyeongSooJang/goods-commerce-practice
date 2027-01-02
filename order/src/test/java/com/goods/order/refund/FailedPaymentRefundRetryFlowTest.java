package com.goods.order.refund;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.OrderFixture;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.RefundStatus;
import com.goods.order.domain.model.FailedPaymentRefund;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class FailedPaymentRefundRetryFlowTest {

    private static final LocalDateTime CANCELED_AT = LocalDateTime.of(2026, 1, 1, 12, 0);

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
    private final UUID adminId = UUID.randomUUID();

    @Test
    void 거절된_환불을_다시_요청하면_새_요청_ID로_보내고_성공하면_완료한다() {
        // given
        Order order = rejectedOrder();
        UUID rejectedRequestId = refundRequestId(order);
        givenRefundStatus(order, "SUCCEEDED");

        // when
        RefundStatus status = orderRefundService.retryPaymentRefund(order.getOrderId(), adminId);

        // then
        assertThat(status).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(claimStatuses(order)).containsExactly("COMPLETED", "COMPLETED");
        ArgumentCaptor<ExternalPaymentRefundRequest> requests = ArgumentCaptor.forClass(ExternalPaymentRefundRequest.class);
        verify(paymentClient, times(2)).requestRefund(requests.capture());
        assertThat(requests.getValue().orderCancelRequestId())
                .isEqualTo(refundRequestId(order))
                .isNotEqualTo(rejectedRequestId);
    }

    @Test
    void 다시_거절되면_목록에_남고_또_다시_요청할_수_있다() {
        // given
        Order order = rejectedOrder();

        // when
        RefundStatus status = orderRefundService.retryPaymentRefund(order.getOrderId(), adminId);

        // then
        assertThat(status).isEqualTo(RefundStatus.FAILED);
        assertThat(claimStatuses(order)).containsExactly("REJECTED", "REJECTED");
        assertThat(myFailedRefunds()).extracting(FailedPaymentRefund::orderId).containsExactly(order.getOrderId());
        givenRefundStatus(order, "SUCCEEDED");
        assertThat(orderRefundService.retryPaymentRefund(order.getOrderId(), adminId)).isEqualTo(RefundStatus.SUCCEEDED);
    }

    @Test
    void payment_호출이_실패하면_처리_중으로_남아_재시도_대상이_된다() {
        // given
        Order order = rejectedOrder();
        given(paymentClient.requestRefund(any())).willThrow(new IllegalStateException("연결 실패"));

        // when
        RefundStatus status = orderRefundService.retryPaymentRefund(order.getOrderId(), adminId);

        // then
        assertThat(status).isEqualTo(RefundStatus.PROCESSING);
        assertThat(claimStatuses(order)).containsExactly("REFUND_PROCESSING", "REFUND_PROCESSING");
        assertThat(claimRepository.findRefundRequestIdsProcessingBefore(LocalDateTime.now().plusMinutes(1)))
                .contains(refundRequestId(order));
    }

    @Test
    void 처리_중인_환불은_다시_요청할_수_없다() {
        // given
        Order order = rejectedOrder();
        givenRefundStatus(order, "PROCESSING");
        orderRefundService.retryPaymentRefund(order.getOrderId(), adminId);

        // when & then
        assertThatThrownBy(() -> orderRefundService.retryPaymentRefund(order.getOrderId(), adminId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYMENT_REFUND_NOT_RETRYABLE);
        verify(paymentClient, times(2)).requestRefund(any());
    }

    @Test
    void 없는_주문의_환불은_다시_요청할_수_없다() {
        assertThatThrownBy(() -> orderRefundService.retryPaymentRefund(UUID.randomUUID(), adminId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_NOT_FOUND);
    }

    @Test
    void 이전_요청_ID의_늦은_결과는_무시한다() {
        // given
        Order order = rejectedOrder();
        UUID rejectedRequestId = refundRequestId(order);
        givenRefundStatus(order, "PROCESSING");
        orderRefundService.retryPaymentRefund(order.getOrderId(), adminId);

        // when
        orderRefundResultEventConsumer.consume(refundResultMessage(order, rejectedRequestId, "SUCCESS"));

        // then
        assertThat(claimStatuses(order)).containsExactly("REFUND_PROCESSING", "REFUND_PROCESSING");
    }

    @Test
    void 다시_요청한_뒤_같은_결제_성공이_와도_새_환불을_만들지_않는다() {
        // given
        Order order = rejectedOrder();
        givenRefundStatus(order, "PROCESSING");
        orderRefundService.retryPaymentRefund(order.getOrderId(), adminId);

        // when
        receiveSuccess(order);

        // then
        verify(paymentClient, times(2)).requestRefund(any());
        assertThat(claimStatuses(order)).containsExactly("REFUND_PROCESSING", "REFUND_PROCESSING");
    }

    @Test
    void 목록에는_거절된_환불만_오래된_것부터_주문별_합계로_나온다() {
        // given
        Order older = rejectedOrder();
        Order newer = rejectedOrder();
        Order completed = canceledOrder();
        givenRefundStatus(completed, "SUCCEEDED");
        receiveSuccess(completed);

        // when
        List<FailedPaymentRefund> refunds = myFailedRefunds();

        // then
        assertThat(refunds).extracting(FailedPaymentRefund::orderId)
                .containsExactly(older.getOrderId(), newer.getOrderId());
        assertThat(refunds.getFirst().buyerId()).isEqualTo(buyerId);
        assertThat(refunds.getFirst().auctionId()).isNull();
        assertThat(refunds.getFirst().refundAmount()).isEqualTo(20_000L);
        assertThat(refunds.getFirst().failedAt()).isNotNull().isBeforeOrEqualTo(refunds.getLast().failedAt());
    }

    @Test
    void 같은_상품의_결제_환불_클레임은_두_개_저장할_수_없다() {
        // given
        Order order = rejectedOrder();

        // when & then
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> saveDuplicatedPaymentRefund(order)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_claims_payment_refund_order_item");
    }

    private void saveDuplicatedPaymentRefund(Order order) {
        Order saved = orderRepository.findByOrderIdForUpdate(order.getOrderId()).orElseThrow();
        Claim duplicated = Claim.createPaymentRefund(saved.getItems().getFirst(), UUID.randomUUID(), CANCELED_AT);
        claimRepository.saveAll(List.of(duplicated));
        jdbcTemplate.execute("SELECT 1");
    }

    private List<FailedPaymentRefund> myFailedRefunds() {
        return orderRefundService.findFailedPaymentRefunds(Pageable.unpaged()).stream()
                .filter(refund -> refund.buyerId().equals(buyerId))
                .toList();
    }

    private Order rejectedOrder() {
        Order order = canceledOrder();
        givenRefundStatus(order, "FAILED");
        receiveSuccess(order);
        return order;
    }

    private Order canceledOrder() {
        Order order = OrderFixture.order(buyerId,
                                         OrderFixture.product(UUID.randomUUID(), 10_000, 1),
                                         OrderFixture.product(UUID.randomUUID(), 5_000, 2));
        order.cancelByPaymentFailure(CANCELED_AT);
        transactionTemplate.executeWithoutResult(status -> orderRepository.save(order));
        return order;
    }

    private void receiveSuccess(Order order) {
        String message = """
                {"eventId": "%s", "eventType": "CARD_CONFIRM_RESULT", "source": "payment-service",
                 "payload": {"orderId": "%s", "status": "SUCCESS", "fail_reason": null, "approvedAt": "%s"}}
                """.formatted(UUID.randomUUID(), order.getOrderId(), Instant.parse("2026-01-01T03:00:00Z"));
        EventEnvelope<PaymentResultEvent> envelope = jsonMapper.readValue(message, new TypeReference<>() {});
        paymentEventConsumer.consume(envelope);
    }

    private void givenRefundStatus(Order order, String refundStatus) {
        given(paymentClient.requestRefund(any())).willReturn(ApiResponse.success(new PaymentRefundResultResponse(
                order.getOrderId(), order.getTotalPrice().amount(), refundStatus, CANCELED_AT)));
    }

    private String refundResultMessage(Order order,
                                       UUID refundRequestId,
                                       String status)
    {
        return """
                {"eventId": "%s", "eventType": "ORDER_REFUND_RESULT", "source": "payment-service",
                 "payload": {"orderId": "%s", "orderCancelRequestId": "%s", "totalRefundAmount": 20000,
                             "status": "%s", "occurredAt": "2026-01-01T03:00:00Z"}}
                """.formatted(UUID.randomUUID(), order.getOrderId(), refundRequestId, status);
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
}
