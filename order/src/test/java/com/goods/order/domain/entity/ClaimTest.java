package com.goods.order.domain.entity;

import com.goods.order.OrderFixture;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.ClaimStatus;
import com.goods.order.domain.enumtype.ClaimType;
import com.goods.order.domain.enumtype.InspectionStatus;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.PickupType;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.enumtype.ReturnRequestStatus;
import com.goods.order.domain.model.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClaimTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    @Test
    void 취소_환불을_시작하면_상품은_취소_처리_중이_되어_배송을_시작할_수_없다() {
        // given
        OrderItem item = preparingItem();

        // when
        cancelClaim(item).startRefund(UUID.randomUUID(), NOW);

        // then
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.CANCEL_PROCESSING);
        assertThatThrownBy(item::startShip)
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CANCELED_ITEM_NOT_SHIPPABLE);
    }

    @Test
    void 배송_중인_상품은_취소_환불을_시작할_수_없다() {
        // given
        OrderItem item = preparingItem();
        item.startShip();
        Claim claim = cancelClaim(item);

        // when & then
        assertThatThrownBy(() -> claim.startRefund(UUID.randomUUID(), NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REQUESTED);
    }

    @Test
    void 결제된_상품의_취소_환불이_실패하면_상품_준비_중으로_돌아가고_클레임은_반려된다() {
        // given
        OrderItem item = preparingItem();
        Claim claim = cancelClaim(item);
        claim.startRefund(UUID.randomUUID(), NOW);

        // when
        claim.failRefund(NOW);

        // then
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.PREPARING);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REJECTED);
    }

    @Test
    void 결제_전_상품의_취소_환불이_실패하면_주문_접수로_돌아간다() {
        // given
        OrderItem item = order().getItems().getFirst();
        Claim claim = cancelClaim(item);
        claim.startRefund(UUID.randomUUID(), NOW);

        // when
        claim.failRefund(NOW);

        // then
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.PENDING);
    }

    @Test
    void 이미_끝난_환불은_다시_실패로_바꿀_수_없다() {
        // given
        Claim claim = cancelClaim(preparingItem());
        claim.startRefund(UUID.randomUUID(), NOW);
        claim.completeRefund(NOW);

        // when & then
        assertThatThrownBy(() -> claim.failRefund(NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(claim.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.CANCELED);
    }

    @Test
    void 취소된_상품의_결제_환불이_끝나도_상품은_취소_상태를_유지한다() {
        // given
        OrderItem item = canceledItem();
        Claim claim = Claim.createPaymentRefund(item, UUID.randomUUID(), NOW);

        // when
        claim.completeRefund(NOW.plusMinutes(1));

        // then
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.COMPLETED);
        assertThat(claim.getCompletedAt()).isEqualTo(NOW.plusMinutes(1));
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.CANCELED);
    }

    @Test
    void 취소된_상품의_결제_환불이_실패해도_상품은_되살아나지_않는다() {
        // given
        OrderItem item = canceledItem();
        Claim claim = Claim.createPaymentRefund(item, UUID.randomUUID(), NOW);

        // when
        claim.failRefund(NOW);

        // then
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REJECTED);
        assertThat(claim.getRejectReason()).isEqualTo("결제 금액을 환불하지 못했습니다.");
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.CANCELED);
    }

    @Test
    void 거절된_결제_환불은_새_요청_ID로_다시_처리_중이_된다() {
        // given
        Claim claim = Claim.createPaymentRefund(canceledItem(), UUID.randomUUID(), NOW);
        claim.failRefund(NOW);
        UUID newRefundRequestId = UUID.randomUUID();

        // when
        claim.restartPaymentRefund(newRefundRequestId, NOW.plusMinutes(1));

        // then
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REFUND_PROCESSING);
        assertThat(claim.getRefundRequestId()).isEqualTo(newRefundRequestId);
        assertThat(claim.getRejectReason()).isNull();
        assertThat(claim.getCompletedAt()).isNull();
        assertThat(claim.getUpdatedAt()).isEqualTo(NOW.plusMinutes(1));
    }

    @Test
    void 처리_중인_결제_환불은_다시_요청할_수_없다() {
        // given
        Claim claim = Claim.createPaymentRefund(canceledItem(), UUID.randomUUID(), NOW);

        // when & then
        assertNotRetryable(claim);
    }

    @Test
    void 완료된_결제_환불은_다시_요청할_수_없다() {
        // given
        Claim claim = Claim.createPaymentRefund(canceledItem(), UUID.randomUUID(), NOW);
        claim.completeRefund(NOW);

        // when & then
        assertNotRetryable(claim);
    }

    @Test
    void 거절된_취소_클레임은_결제_환불로_다시_요청할_수_없다() {
        // given
        Claim claim = cancelClaim(preparingItem());
        claim.startRefund(UUID.randomUUID(), NOW);
        claim.failRefund(NOW);

        // when & then
        assertNotRetryable(claim);
    }

    @Test
    void 두_상품_중_하나만_취소되면_주문은_일부_취소가_된다() {
        // given
        Order order = paidOrder();
        order.addItem(UUID.randomUUID(), UUID.randomUUID(), "상품2", new Money(5_000), 1, null);
        Claim claim = cancelClaim(order.getItems().getFirst());
        claim.startRefund(UUID.randomUUID(), NOW);
        claim.completeRefund(NOW);

        // when
        order.updateStatusAfterCancel(NOW);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PARTIAL_CANCELED);
    }

    @Test
    void 반품_환불이_실패하면_다시_검수할_수_있는_상태로_돌아간다() {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();
        startRefund(returnRequest);

        // when
        returnRequest.getClaim().failRefund(NOW);
        returnRequest.failRefund(NOW);

        // then
        assertThat(returnRequest.getStatus()).isEqualTo(ReturnRequestStatus.RECEIVED);
        assertThat(returnRequest.getInspectionStatus()).isEqualTo(InspectionStatus.PENDING);
        assertThat(returnRequest.getClaim().getStatus()).isEqualTo(ClaimStatus.REQUESTED);
        assertThat(returnRequest.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.RETURN_REQUESTED);
    }

    @Test
    void 환불_처리_중인_반품은_다시_환불을_시작할_수_없다() {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();
        startRefund(returnRequest);

        // when & then
        assertThatThrownBy(() -> startRefund(returnRequest))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RETURN_NOT_INSPECTABLE);
    }

    @Test
    void 검수에_불합격하면_반품과_클레임이_반려되고_상품은_배송_완료로_돌아간다() {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();

        // when
        returnRequest.reject(returnRequest.getSellerId(), ResponsibilityType.BUYER, "사용 흔적", NOW);

        // then
        assertThat(returnRequest.getStatus()).isEqualTo(ReturnRequestStatus.FAILED);
        assertThat(returnRequest.getInspectionStatus()).isEqualTo(InspectionStatus.COMPLETED);
        assertThat(returnRequest.getFailReason()).isEqualTo("사용 흔적");
        assertThat(returnRequest.getClaim().getStatus()).isEqualTo(ClaimStatus.REJECTED);
        assertThat(returnRequest.getClaim().getResponsibilityType()).isEqualTo(ResponsibilityType.BUYER);
        assertThat(returnRequest.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.DELIVERED);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void 반려_사유가_없으면_검수_불합격으로_처리할_수_없다(String rejectReason) {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();

        // when & then
        assertThatThrownBy(() -> returnRequest.reject(returnRequest.getSellerId(), null, rejectReason, NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_INSPECTION_REQUEST);
        assertThat(returnRequest.getStatus()).isEqualTo(ReturnRequestStatus.RECEIVED);
    }

    @Test
    void 귀책_대상이_없으면_검수_합격으로_처리할_수_없다() {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();

        // when & then
        assertThatThrownBy(() -> returnRequest.startRefund(returnRequest.getSellerId(), null, UUID.randomUUID(), NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_INSPECTION_REQUEST);
    }

    @Test
    void 다른_판매자는_반품을_합격시킬_수_없다() {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();

        // when & then
        assertThatThrownBy(() -> returnRequest.startRefund(UUID.randomUUID(), ResponsibilityType.SELLER, UUID.randomUUID(), NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_FORBIDDEN);
    }

    @Test
    void 다른_판매자는_반품을_반려할_수_없다() {
        // given
        ReturnRequest returnRequest = receivedReturnRequest();

        // when & then
        assertThatThrownBy(() -> returnRequest.reject(UUID.randomUUID(), null, "사유", NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_FORBIDDEN);
    }

    private void assertNotRetryable(Claim claim) {
        assertThatThrownBy(() -> claim.restartPaymentRefund(UUID.randomUUID(), NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYMENT_REFUND_NOT_RETRYABLE);
    }

    private void startRefund(ReturnRequest returnRequest) {
        returnRequest.startRefund(returnRequest.getSellerId(), ResponsibilityType.SELLER, UUID.randomUUID(), NOW);
    }

    private ReturnRequest receivedReturnRequest() {
        OrderItem item = preparingItem();
        item.startShip();
        item.deliver();
        item.requestReturn();
        Claim claim = Claim.create(item, item.getSellerId(), ClaimType.RETURN, "불량", null, RequesterType.BUYER, null);
        ReturnRequest returnRequest = ReturnRequest.create(claim, PickupType.PICKUP_REQUEST, "주소");
        returnRequest.receive();
        return returnRequest;
    }

    private Claim cancelClaim(OrderItem item) {
        return Claim.create(item, item.getSellerId(), ClaimType.CANCEL, "단순 변심", null, RequesterType.BUYER, null);
    }

    private OrderItem canceledItem() {
        Order order = order();
        order.cancelByPaymentFailure(NOW);
        return order.getItems().getFirst();
    }

    private OrderItem preparingItem() {
        OrderItem item = paidOrder().getItems().getFirst();
        item.prepare();
        return item;
    }

    private Order paidOrder() {
        Order order = order();
        order.confirm();
        return order;
    }

    private Order order() {
        return OrderFixture.order(UUID.randomUUID(), OrderFixture.product(UUID.randomUUID(), 10_000, 1));
    }
}
