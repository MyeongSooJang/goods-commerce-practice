package com.goods.order.refund;

import com.goods.order.OrderFixture;
import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.AuctionDepositHandling;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalSellerRefundRequest;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.presentation.dto.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@SpringBootTest
class AuctionDepositRefundRequestFlowTest {

    @Autowired private OrderRefundService orderRefundService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final UUID auctionId = UUID.randomUUID();

    @ParameterizedTest
    @EnumSource(value = RequesterType.class, names = {"BUYER", "SELLER"})
    void 낙찰_주문을_발송_전에_취소하면_누가_요청했든_보증금_몰수를_보낸다(RequesterType requesterType) {
        // given
        Order order = saveConfirmed(auctionOrder());

        // when
        cancel(order, requesterType);

        // then
        ExternalPaymentRefundRequest request = paymentRefundRequest();
        assertThat(request.auctionId()).isEqualTo(auctionId);
        assertThat(request.auctionDepositHandling()).isEqualTo(AuctionDepositHandling.FORFEIT);
    }

    @ParameterizedTest
    @EnumSource(ResponsibilityType.class)
    void 낙찰_주문을_반품하면_귀책과_상관없이_보증금_반환을_보낸다(ResponsibilityType responsibilityType) {
        // given
        Order order = saveConfirmed(auctionOrder());
        UUID returnRequestId = receivedReturnRequestId(order);

        // when
        orderRefundService.inspectReturn(returnRequestId, sellerId,
                new ReturnInspectCommand(InspectionResult.PASS, responsibilityType, null));

        // then
        ArgumentCaptor<ExternalSellerRefundRequest> request = ArgumentCaptor.forClass(ExternalSellerRefundRequest.class);
        verify(paymentClient).requestSellerRefund(request.capture());
        assertThat(request.getValue().auctionId()).isEqualTo(auctionId);
        assertThat(request.getValue().auctionDepositHandling()).isEqualTo(AuctionDepositHandling.REFUND);
    }

    @Test
    void 낙찰_주문의_결제_환불은_보증금_처리를_보내지_않는다() {
        // given
        Order order = auctionOrder();
        UUID refundRequestId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> {
            Order saved = orderRepository.save(order);
            saved.cancelByLostWin(LocalDateTime.now());
            Claims refunds = saved.refundUnacceptedPayment(
                    new Claims(List.of()), refundRequestId, Instant.now(), LocalDateTime.now());
            claimRepository.saveAll(refunds.claims());
        });
        given(paymentClient.requestRefund(any())).willReturn(response(order));

        // when
        orderRefundService.requestRefund(refundRequestId);

        // then
        ExternalPaymentRefundRequest request = paymentRefundRequest();
        assertThat(request.auctionId()).isNull();
        assertThat(request.auctionDepositHandling()).isNull();
    }

    @Test
    void 일반_주문의_취소는_보증금_처리를_보내지_않는다() {
        // given
        Order order = saveConfirmed(OrderFixture.order(buyerId, OrderFixture.product(sellerId, 10_000, 1)));

        // when
        cancel(order, RequesterType.BUYER);

        // then
        ExternalPaymentRefundRequest request = paymentRefundRequest();
        assertThat(request.auctionId()).isNull();
        assertThat(request.auctionDepositHandling()).isNull();
    }

    private Order auctionOrder() {
        Order order = Order.createForAuction(
                UUID.randomUUID().toString().substring(0, 14), auctionId, buyerId, "낙찰 상품", null, null);
        order.addItem(UUID.randomUUID(), sellerId, "낙찰 상품", BigDecimal.valueOf(10_000), 1, null);
        return order;
    }

    private Order saveConfirmed(Order order) {
        transactionTemplate.executeWithoutResult(status -> {
            Order saved = orderRepository.save(order);
            saved.confirm();
            deliveryRepository.saveAll(saved.prepareDeliveries());
        });
        given(paymentClient.requestRefund(any())).willReturn(response(order));
        given(paymentClient.requestSellerRefund(any())).willReturn(response(order));
        return order;
    }

    private void cancel(Order order, RequesterType requesterType) {
        UUID orderItemId = order.getItems().getFirst().getOrderItemId();
        orderRefundService.cancelOrder(order.getOrderId(), buyerId,
                new OrderCancelCommand(List.of(new ClaimItemCommand(orderItemId, "단순 변심", null)), requesterType, true));
    }

    private UUID receivedReturnRequestId(Order order) {
        UUID orderItemId = order.getItems().getFirst().getOrderItemId();
        jdbcTemplate.update("UPDATE order_service.order_items SET order_item_status = 'DELIVERED' WHERE order_item_id = ?", orderItemId);
        jdbcTemplate.update("UPDATE order_service.orders SET order_status = 'DELIVERED' WHERE order_id = ?", order.getOrderId());
        cancel(order, RequesterType.BUYER);
        jdbcTemplate.update("UPDATE order_service.return_requests SET status = 'RECEIVED' WHERE order_item_id = ?", orderItemId);
        return jdbcTemplate.queryForObject(
                "SELECT return_request_id FROM order_service.return_requests WHERE order_item_id = ?", UUID.class, orderItemId);
    }

    private ExternalPaymentRefundRequest paymentRefundRequest() {
        ArgumentCaptor<ExternalPaymentRefundRequest> request = ArgumentCaptor.forClass(ExternalPaymentRefundRequest.class);
        verify(paymentClient).requestRefund(request.capture());
        return request.getValue();
    }

    private ApiResponse<PaymentRefundResultResponse> response(Order order) {
        return ApiResponse.success(new PaymentRefundResultResponse(
                order.getOrderId(), BigDecimal.valueOf(10_000), "SUCCEEDED", LocalDateTime.of(2026, 1, 1, 12, 0)));
    }
}
