package com.goods.order.domain.model;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.ClaimStatus;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.enumtype.PickupType;
import com.goods.order.domain.enumtype.RequesterType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClaimsTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    private Order order;
    private Claim cancelClaim;
    private Claim returnClaim;

    @BeforeEach
    void setUp() {
        order = order(UUID.randomUUID(), product(UUID.randomUUID(), 1_000, 1), product(UUID.randomUUID(), 2_000, 1));
        order.confirm();
        order.prepareDeliveries();
        OrderItem deliveredItem = order.getItems().getLast();
        deliveredItem.startShip();
        deliveredItem.deliver();
        cancelClaim = requestClaim(order.getItems().getFirst());
        returnClaim = requestClaim(deliveredItem);
    }

    @Test
    void 가장_최근_반품이_거절된_상품은_거절_사유를_알려준다() {
        // given
        returnClaim.reject(null, "사용 흔적", NOW);
        Claims claims = new Claims(List.of(returnClaim));

        // when & then
        assertThat(claims.findReturnRejectReason(returnClaim.getOrderItem())).isEqualTo("사용 흔적");
    }

    @Test
    void 거절된_뒤_다시_반품을_신청하면_거절_사유를_알려주지_않는다() {
        // given
        returnClaim.reject(null, "사용 흔적", NOW);
        Claim reappliedClaim = requestClaim(returnClaim.getOrderItem());
        ReflectionTestUtils.setField(returnClaim, "requestedAt", NOW);
        ReflectionTestUtils.setField(reappliedClaim, "requestedAt", NOW.plusDays(1));
        Claims claims = new Claims(List.of(reappliedClaim, returnClaim));

        // when & then
        assertThat(claims.findReturnRejectReason(returnClaim.getOrderItem())).isNull();
    }

    @Test
    void 반품_신청이_없는_상품은_거절_사유가_없다() {
        // given
        returnClaim.reject(null, "사용 흔적", NOW);
        Claims claims = new Claims(List.of(returnClaim));

        // when & then
        assertThat(claims.findReturnRejectReason(cancelClaim.getOrderItem())).isNull();
    }

    @Test
    void 발송_전_취소의_환불_실패_사유는_반품_거절_사유가_아니다() {
        // given
        cancelClaim.startRefund(UUID.randomUUID(), NOW);
        cancelClaim.failRefund(NOW);
        Claims claims = new Claims(List.of(cancelClaim));

        // when & then
        assertThat(claims.findReturnRejectReason(cancelClaim.getOrderItem())).isNull();
    }

    @Test
    void 취소와_반품이_섞이면_각각_센다() {
        // given
        Claims claims = new Claims(List.of(cancelClaim, returnClaim));

        // when & then
        assertThat(claims.countCancels()).isEqualTo(1);
        assertThat(claims.countReturns()).isEqualTo(1);
    }

    @Test
    void 환불을_시작하면_취소만_환불_처리_중이_되고_반품은_검수를_기다린다() {
        // given
        Claims claims = new Claims(List.of(cancelClaim, returnClaim));

        // when
        claims.startCancelRefund(UUID.randomUUID(), NOW);

        // then
        assertThat(cancelClaim.getStatus()).isEqualTo(ClaimStatus.REFUND_PROCESSING);
        assertThat(returnClaim.getStatus()).isEqualTo(ClaimStatus.REQUESTED);
    }

    @Test
    void 반품에만_반품_요청을_만든다() {
        // given
        Claims claims = new Claims(List.of(cancelClaim, returnClaim));

        // when
        List<ReturnRequest> returnRequests = claims.createReturnRequests(PickupType.PICKUP_REQUEST, "주소");

        // then
        assertThat(returnRequests).extracting(ReturnRequest::getClaim).containsExactly(returnClaim);
    }

    @Test
    void 주문의_모든_상품을_환불하면_전체_환불이다() {
        assertThat(new Claims(List.of(cancelClaim, returnClaim)).findRefundType()).isEqualTo(PaymentRefundType.FULL);
    }

    @Test
    void 주문의_일부_상품만_환불하면_부분_환불이다() {
        assertThat(new Claims(List.of(cancelClaim)).findRefundType()).isEqualTo(PaymentRefundType.PARTIAL);
    }

    @Test
    void 결제_환불은_고객의_취소나_반품으로_세지_않는다() {
        // given
        Claims claims = new Claims(List.of(Claim.createPaymentRefund(order.getItems().getFirst(), UUID.randomUUID(), NOW)));

        // when & then
        assertThat(claims.hasPaymentRefund()).isTrue();
        assertThat(claims.hasCancel()).isFalse();
        assertThat(claims.hasReturn()).isFalse();
    }

    @Test
    void 결제_환불_클레임이_없으면_다시_요청할_수_없다() {
        // given
        Claims claims = new Claims(List.of(cancelClaim, returnClaim));

        // when & then
        assertThatThrownBy(() -> claims.restartPaymentRefund(UUID.randomUUID(), NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYMENT_REFUND_NOT_RETRYABLE);
    }

    private Claim requestClaim(OrderItem orderItem) {
        return order.requestClaim(order.getBuyerId(), orderItem.getOrderItemId(), "사유", null, RequesterType.BUYER);
    }
}
