package com.goods.order.domain.entity;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.ClaimStatus;
import com.goods.order.domain.enumtype.DeliveryStatus;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.model.OrderProduct;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class OrderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);
    private static final Claims NO_CLAIMS = new Claims(List.of());
    private static final UUID BUYER_ID = UUID.randomUUID();
    private static final UUID FIRST_SELLER_ID = UUID.randomUUID();
    private static final UUID SECOND_SELLER_ID = UUID.randomUUID();

    @Test
    void 배송을_준비하면_주문_상품마다_판매자의_배송이_하나씩_만들어진다() {
        // given
        Order order = confirmedOrder();
        OrderItem firstItem = order.getItems().getFirst();
        OrderItem secondItem = order.getItems().getLast();

        // when
        List<Delivery> deliveries = order.prepareDeliveries();

        // then
        assertThat(deliveries)
                .extracting(Delivery::getOrderItem, Delivery::getSellerId, Delivery::getBuyerId, Delivery::getStatus)
                .containsExactly(
                        tuple(firstItem, FIRST_SELLER_ID, BUYER_ID, DeliveryStatus.PREPARING),
                        tuple(secondItem, SECOND_SELLER_ID, BUYER_ID, DeliveryStatus.PREPARING)
                );
    }

    @Test
    void 배송을_준비하면_모든_주문_상품이_상품_준비_중이_된다() {
        // given
        Order order = confirmedOrder();

        // when
        order.prepareDeliveries();

        // then
        assertThat(order.getItems())
                .extracting(OrderItem::getStatus)
                .containsExactly(OrderItemStatus.PREPARING, OrderItemStatus.PREPARING);
    }

    @Test
    void 이미_배송을_준비한_주문은_배송을_다시_준비할_수_없다() {
        // given
        Order order = confirmedOrder();
        order.prepareDeliveries();

        // when & then
        assertThatThrownBy(order::prepareDeliveries)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("상품 준비 중 전환은 주문 접수 상태에서만 가능합니다.");
    }

    @Test
    void 주문을_만들면_첫_상품이_대표_상품이_되고_금액은_상품별_합계이다() {
        // when
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1), product(SECOND_SELLER_ID, 5_000, 2));

        // then
        assertThat(order.getTotalPrice()).isEqualByComparingTo("20000");
        assertThat(order.getItemCount()).isEqualTo(2);
        assertThat(order.getRepresentativeProductName()).isEqualTo("상품");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @ParameterizedTest
    @CsvSource({"INSUFFICIENT_STOCK, INSUFFICIENT_STOCK", "NOT_FOR_SALE, PRODUCT_NOT_ORDERABLE"})
    void 구매할_수_없는_상품이_있으면_주문을_만들_수_없다(ProductOrderStatus status, ErrorCode errorCode) {
        // given
        OrderProduct product = product(FIRST_SELLER_ID, BigDecimal.TEN, 1, status);

        // when & then
        assertErrorCode(() -> order(BUYER_ID, product), errorCode);
    }

    @Test
    void 결제_금액이_주문_금액과_다르면_거절한다() {
        // given
        Order order = confirmedOrder();

        // when & then
        assertErrorCode(() -> order.validatePaymentAmount(new BigDecimal("19999")), ErrorCode.INVALID_PAYMENT_AMOUNT);
    }

    @Test
    void 결제_금액은_소수점_자릿수가_달라도_값이_같으면_통과한다() {
        // given
        Order order = confirmedOrder();

        // when & then
        assertThatCode(() -> order.validatePaymentAmount(new BigDecimal("20000.00"))).doesNotThrowAnyException();
    }

    @Test
    void 결제_기한_안이면_낙찰_주문을_다른_배송지로_다시_수락할_수_있다() {
        // given
        Order order = auctionOrder(NOW);
        acceptWin(order, "주소", NOW.minusHours(1));

        // when
        acceptWin(order, "다른 주소", NOW);

        // then
        assertThat(order.getAddress()).isEqualTo("다른 주소");
    }

    @Test
    void 결제_기한이_지난_낙찰_주문은_수락할_수_없다() {
        // given
        Order order = auctionOrder(NOW);

        // when & then
        assertErrorCode(() -> acceptWin(order, "주소", NOW.plusNanos(1)), ErrorCode.AUCTION_PAYMENT_OVERDUE);
        assertThat(order.getAddress()).isNull();
    }

    @Test
    void 이미_결제한_낙찰_주문은_다시_수락할_수_없다() {
        // given
        Order order = auctionOrder(NOW);
        order.confirm();

        // when & then
        assertErrorCode(() -> acceptWin(order, "주소", NOW), ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
    }

    @Test
    void 일반_주문은_낙찰_주문으로_수락할_수_없다() {
        // given
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1));

        // when & then
        assertErrorCode(() -> acceptWin(order, "다른 주소", NOW), ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
        assertThat(order.getAddress()).isEqualTo("주소");
    }

    @Test
    void 결제_기한이_없는_예전_낙찰_주문은_기한으로_거절하지_않는다() {
        // given
        Order order = auctionOrder(null);

        // when & then
        assertThatCode(() -> order.validatePayableAt(NOW)).doesNotThrowAnyException();
    }

    @Test
    void 낙찰_주문은_결제에_실패해도_취소되지_않는다() {
        // given
        Order order = auctionOrder(NOW);

        // when
        boolean canceled = order.cancelByPaymentFailure(NOW);

        // then
        assertThat(canceled).isFalse();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void 배송이_끝나지_않은_주문은_구매_확정할_수_없다() {
        // given
        Order order = confirmedOrder();

        // when & then
        assertErrorCode(order::complete, ErrorCode.ORDER_CANNOT_CONFIRM);
    }

    @Test
    void 배송이_끝난_주문을_구매_확정하면_모든_상품이_확정된다() {
        // given
        Order order = deliveredOrder();

        // when
        order.complete();

        // then
        assertThat(order.isCompleted()).isTrue();
        assertThat(order.getItems()).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.COMPLETED);
    }

    @Test
    void 반품_중인_상품은_주문을_구매_확정해도_확정되지_않는다() {
        // given
        Order order = deliveredOrder();
        OrderItem returnItem = order.getItems().getFirst();
        returnItem.requestReturn();

        // when
        order.complete();

        // then
        assertThat(returnItem.getStatus()).isEqualTo(OrderItemStatus.RETURN_REQUESTED);
        assertThat(order.isCompleted()).isFalse();
    }

    @Test
    void 일부_상품만_구매_확정하면_주문은_확정되지_않는다() {
        // given
        Order order = deliveredOrder();

        // when
        order.completeItem(order.getItems().getFirst().getOrderItemId());

        // then
        assertThat(order.isCompleted()).isFalse();
    }

    @Test
    void 마지막_상품까지_구매_확정하면_주문이_확정된다() {
        // given
        Order order = deliveredOrder();
        order.completeItem(order.getItems().getFirst().getOrderItemId());

        // when
        order.completeItem(order.getItems().getLast().getOrderItemId());

        // then
        assertThat(order.isCompleted()).isTrue();
    }

    @Test
    void 배송이_끝나지_않은_상품은_구매_확정할_수_없다() {
        // given
        Order order = confirmedOrder();
        UUID orderItemId = order.getItems().getFirst().getOrderItemId();

        // when & then
        assertErrorCode(() -> order.completeItem(orderItemId), ErrorCode.ORDER_ITEM_CANNOT_CONFIRM);
    }

    @Test
    void 주문에_없는_상품은_구매_확정할_수_없다() {
        // given
        Order order = deliveredOrder();

        // when & then
        assertErrorCode(() -> order.completeItem(UUID.randomUUID()), ErrorCode.ORDER_ITEM_NOT_FOUND);
    }

    @Test
    void 주문을_확정하면_상품이_모두_끝난_판매자를_중복_없이_돌려준다() {
        // given
        Order order = deliver(order(
                BUYER_ID,
                product(FIRST_SELLER_ID, 1_000, 1),
                product(SECOND_SELLER_ID, 1_000, 1),
                product(FIRST_SELLER_ID, 1_000, 1)
        ));

        // when & then
        assertThat(order.complete()).containsExactly(FIRST_SELLER_ID, SECOND_SELLER_ID);
    }

    @Test
    void 반품_중인_상품이_남은_판매자는_확정이_끝나지_않은_것으로_본다() {
        // given
        Order order = deliver(order(
                BUYER_ID,
                product(FIRST_SELLER_ID, 1_000, 1),
                product(FIRST_SELLER_ID, 2_000, 1),
                product(SECOND_SELLER_ID, 1_000, 1)
        ));
        order.getItems().getFirst().requestReturn();

        // when & then
        assertThat(order.complete()).containsExactly(SECOND_SELLER_ID);
    }

    @Test
    void 반품이_반려된_뒤_다시_확정하면_그_판매자만_돌려준다() {
        // given
        Order order = deliveredOrder();
        OrderItem returnItem = order.getItems().getFirst();
        returnItem.requestReturn();
        order.complete();
        returnItem.cancelReturn();

        // when & then
        assertThat(order.complete()).containsExactly(FIRST_SELLER_ID);
    }

    @Test
    void 상품별로_확정하면_그_판매자의_마지막_상품에서_한_번만_돌려준다() {
        // given
        Order order = deliver(order(
                BUYER_ID,
                product(FIRST_SELLER_ID, 1_000, 1),
                product(FIRST_SELLER_ID, 2_000, 1),
                product(SECOND_SELLER_ID, 1_000, 1)
        ));

        // when
        List<UUID> first = order.completeItem(order.getItems().get(0).getOrderItemId());
        List<UUID> second = order.completeItem(order.getItems().get(1).getOrderItemId());

        // then
        assertThat(first).isEmpty();
        assertThat(second).containsExactly(FIRST_SELLER_ID);
    }

    @Test
    void 모든_상품이_취소된_판매자는_확정된_판매자가_아니다() {
        // given
        Order order = confirmedOrder();
        OrderItem canceledItem = order.getItems().getFirst();
        cancel(canceledItem);

        // when & then
        assertThat(order.findSettledSellerIds(List.of(canceledItem))).isEmpty();
    }

    @Test
    void 배송_전_상품에_클레임을_요청하면_요청자_귀책의_취소가_된다() {
        // given
        Order order = confirmedOrder();

        // when
        Claim claim = requestClaim(order, BUYER_ID);

        // then
        assertThat(claim.isCancel()).isTrue();
        assertThat(claim.getResponsibilityType()).isEqualTo(ResponsibilityType.BUYER);
    }

    @Test
    void 배송이_끝난_상품에_클레임을_요청하면_귀책을_정하지_않은_반품이_된다() {
        // given
        Order order = deliveredOrder();

        // when
        Claim claim = requestClaim(order, BUYER_ID);

        // then
        assertThat(claim.isCancel()).isFalse();
        assertThat(claim.getResponsibilityType()).isNull();
        assertThat(claim.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.RETURN_REQUESTED);
    }

    @Test
    void 배송_중인_상품에는_클레임을_요청할_수_없다() {
        // given
        Order order = confirmedOrder();
        order.prepareDeliveries();
        order.getItems().getFirst().startShip();

        // when & then
        assertErrorCode(() -> requestClaim(order, BUYER_ID), ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
    }

    @Test
    void 다른_회원은_클레임을_요청할_수_없다() {
        // given
        Order order = confirmedOrder();

        // when & then
        assertErrorCode(() -> requestClaim(order, UUID.randomUUID()), ErrorCode.ORDER_FORBIDDEN);
    }

    @Test
    void 낙찰을_잃어_취소된_주문의_상품은_취소나_환불을_신청할_수_없다() {
        Order order = auctionOrder(NOW);
        order.addItem(UUID.randomUUID(), UUID.randomUUID(), "낙찰 상품", new BigDecimal("90000"), 1, null);

        assertThat(order.cancelByLostWin(NOW)).isTrue();

        UUID orderItemId = order.getItems().getFirst().getOrderItemId();
        assertErrorCode(() -> order.requestClaim(order.getBuyerId(), orderItemId, "변심", "상세", RequesterType.BUYER),
                        ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
    }

    @Test
    void 이미_결제된_주문은_낙찰을_잃어도_취소하지_않는다() {
        Order order = auctionOrder(NOW);
        order.confirm();

        assertThat(order.cancelByLostWin(NOW)).isFalse();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void 취소된_일반_주문은_결제할_수_없다() {
        // given
        Order order = canceledOrder();

        // when & then
        assertErrorCode(() -> order.validatePayableAt(NOW), ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
    }

    @Test
    void 이미_결제한_일반_주문은_다시_결제할_수_없다() {
        // given
        Order order = confirmedOrder();

        // when & then
        assertErrorCode(() -> order.validatePayableAt(NOW), ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
    }

    @Test
    void 결제를_기다리는_일반_주문은_결제할_수_있다() {
        // given
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1));

        // when & then
        assertThatCode(() -> order.validatePayableAt(NOW)).doesNotThrowAnyException();
    }

    @Test
    void 결제_기한과_같은_시각에_승인된_결제로_주문이_확정된다() {
        // given
        Order order = auctionOrder(NOW);

        // when
        boolean confirmed = order.confirmPaidAt(instant(NOW));

        // then
        assertThat(confirmed).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void 결제_기한을_넘겨_승인된_결제로는_주문이_확정되지_않는다() {
        // given
        Order order = auctionOrder(NOW);

        // when
        boolean confirmed = order.confirmPaidAt(instant(NOW).plusNanos(1));

        // then
        assertThat(confirmed).isFalse();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void 결제_기한을_넘겨_승인되면_주문과_상품을_취소하고_환불을_시작한다() {
        // given
        Order order = auctionOrderWithItem(NOW);
        UUID refundRequestId = UUID.randomUUID();

        // when
        Claims refundClaims = order.refundUnacceptedPayment(NO_CLAIMS,
                                                            refundRequestId,
                                                            instant(NOW).plusNanos(1),
                                                            NOW.plusMinutes(1));

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(order.getItems()).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.CANCELED);
        assertThat(refundClaims.claims())
                .extracting(Claim::getRefundRequestId, Claim::getStatus)
                .containsExactly(tuple(refundRequestId, ClaimStatus.REFUND_PROCESSING));
    }

    @Test
    void 취소된_주문에_결제_성공이_오면_모든_상품을_전액_환불한다() {
        // given
        Order order = canceledOrder();

        // when
        Claims refundClaims = refundUnacceptedPayment(order, NO_CLAIMS);

        // then
        assertThat(refundClaims.findOrderItems()).containsExactlyElementsOf(order.getItems());
        assertThat(refundClaims.findRefundType()).isEqualTo(PaymentRefundType.FULL);
        assertThat(refundClaims.findReason()).isNotBlank();
    }

    @Test
    void 기한_안에_승인된_결제는_결제를_기다리는_주문을_취소하거나_환불하지_않는다() {
        // given
        Order order = auctionOrderWithItem(NOW);

        // when
        Claims refundClaims = refundUnacceptedPayment(order, NO_CLAIMS);

        // then
        assertThat(refundClaims.isEmpty()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CREATED", "CANCELED"}, mode = EnumSource.Mode.EXCLUDE)
    void 이미_결제된_주문은_결제_성공이_다시_와도_그대로_두고_환불하지_않는다(OrderStatus status) {
        // given
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1));
        ReflectionTestUtils.setField(order, "status", status);

        // when
        boolean confirmed = order.confirmPaidAt(instant(NOW));
        Claims refundClaims = refundUnacceptedPayment(order, NO_CLAIMS);

        // then
        assertThat(confirmed).isFalse();
        assertThat(refundClaims.isEmpty()).isTrue();
        assertThat(order.getStatus()).isEqualTo(status);
    }

    @Test
    void 이미_결제_환불을_요청한_주문은_다시_환불하지_않는다() {
        // given
        Order order = canceledOrder();
        Claims previousClaims = refundUnacceptedPayment(order, NO_CLAIMS);

        // when & then
        assertThat(refundUnacceptedPayment(order, previousClaims).isEmpty()).isTrue();
    }

    @Test
    void 결제_환불이_실패로_끝난_주문도_새_환불을_만들지_않는다() {
        // given
        Order order = canceledOrder();
        Claims previousClaims = refundUnacceptedPayment(order, NO_CLAIMS);
        previousClaims.failRefund(NOW);

        // when & then
        assertThat(refundUnacceptedPayment(order, previousClaims).isEmpty()).isTrue();
    }

    @Test
    void 결제_전_취소_신청이_반려된_적이_있어도_취소된_주문의_결제는_환불한다() {
        // given
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1));
        Claims rejectedClaims = new Claims(List.of(requestClaim(order, BUYER_ID)));
        rejectedClaims.startCancelRefund(UUID.randomUUID(), NOW);
        rejectedClaims.failRefund(NOW);
        order.cancelByPaymentFailure(NOW);

        // when & then
        assertThat(refundUnacceptedPayment(order, rejectedClaims).isEmpty()).isFalse();
    }

    private Claims refundUnacceptedPayment(Order order, Claims previousClaims) {
        return order.refundUnacceptedPayment(previousClaims,
                                             UUID.randomUUID(),
                                             instant(NOW),
                                             NOW);
    }

    private Instant instant(LocalDateTime dateTime) {
        return dateTime.atZone(ZoneId.systemDefault()).toInstant();
    }

    private Order canceledOrder() {
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1), product(SECOND_SELLER_ID, 5_000, 2));
        order.cancelByPaymentFailure(NOW);
        return order;
    }

    private Order auctionOrderWithItem(LocalDateTime paymentDueAt) {
        Order order = auctionOrder(paymentDueAt);
        order.addItem(UUID.randomUUID(), FIRST_SELLER_ID, "낙찰 상품", new BigDecimal("90000"), 1, null);
        return order;
    }

    private Order auctionOrder(LocalDateTime paymentDueAt) {
        return Order.createForAuction("20260101000001",
                                      UUID.randomUUID(),
                                      BUYER_ID,
                                      "낙찰 상품",
                                      null,
                                      paymentDueAt);
    }

    private void acceptWin(Order order, String address, LocalDateTime now) {
        order.acceptWin(address,
                        "상세",
                        "12345",
                        "수령인",
                        "01000000000",
                        now);
    }

    private void cancel(OrderItem orderItem) {
        orderItem.startCancel(NOW);
        orderItem.completeCancel(NOW);
    }

    private Claim requestClaim(Order order, UUID memberId) {
        UUID orderItemId = order.getItems().getFirst().getOrderItemId();
        return order.requestClaim(memberId, orderItemId, "단순 변심", null, RequesterType.BUYER);
    }

    private void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
        assertThatThrownBy(callable)
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(errorCode);
    }

    private Order deliveredOrder() {
        return deliver(order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1), product(SECOND_SELLER_ID, 5_000, 2)));
    }

    private Order deliver(Order order) {
        order.confirm();
        order.prepareDeliveries();
        order.getItems().forEach(OrderItem::startShip);
        order.getItems().forEach(OrderItem::deliver);
        return order;
    }

    private Order confirmedOrder() {
        Order order = order(BUYER_ID, product(FIRST_SELLER_ID, 10_000, 1), product(SECOND_SELLER_ID, 5_000, 2));
        order.confirm();
        return order;
    }

    @Test
    void 낙찰을_잃은_결제_완료_주문은_상품까지_취소하고_전액_환불한다() {
        // given
        Order order = paidAuctionOrder();
        UUID refundRequestId = UUID.randomUUID();

        // when
        Claims refundClaims = order.cancelPaidByLostWin(NO_CLAIMS, refundRequestId, NOW);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(order.getItems()).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.CANCELED);
        assertThat(refundClaims.findRefundType()).isEqualTo(PaymentRefundType.FULL);
        assertThat(refundClaims.claims())
                .extracting(Claim::getRefundRequestId, Claim::getStatus)
                .containsExactly(tuple(refundRequestId, ClaimStatus.REFUND_PROCESSING));
    }

    @Test
    void 낙찰을_잃어_이미_환불한_주문은_다시_환불하지_않는다() {
        // given
        Order order = paidAuctionOrder();
        Claims previousClaims = order.cancelPaidByLostWin(NO_CLAIMS, UUID.randomUUID(), NOW);

        // when & then
        assertThat(order.cancelPaidByLostWin(previousClaims, UUID.randomUUID(), NOW).isEmpty()).isTrue();
    }

    @Test
    void 구매자의_취소_환불이_처리_중이면_낙찰을_잃어도_또_환불하지_않는다() {
        // given
        Order order = paidAuctionOrder();
        Claims cancelClaims = new Claims(List.of(requestClaim(order, BUYER_ID)));
        cancelClaims.startCancelRefund(UUID.randomUUID(), NOW);

        // when
        Claims refundClaims = order.cancelPaidByLostWin(cancelClaims, UUID.randomUUID(), NOW);

        // then
        assertThat(refundClaims.isEmpty()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"SHIPPING", "PARTIAL_SHIPPING", "DELIVERED", "COMPLETED"})
    void 배송이_출발한_주문은_낙찰을_잃어도_자동으로_취소하지_않는다(OrderStatus status) {
        // given
        Order order = paidAuctionOrder();
        ReflectionTestUtils.setField(order, "status", status);

        // when
        Claims refundClaims = order.cancelPaidByLostWin(NO_CLAIMS, UUID.randomUUID(), NOW);

        // then
        assertThat(order.isShippingStarted()).isTrue();
        assertThat(refundClaims.isEmpty()).isTrue();
        assertThat(order.getStatus()).isEqualTo(status);
    }

    @ParameterizedTest(name = "기한 {0}초 뒤 승인 → {1}")
    @CsvSource({"-1, true", "0, true", "1, false"})
    void 기한까지_승인됐는데_취소된_낙찰_주문만_보증금_반환_대상으로_알린다(long secondsAfterDue, boolean expected) {
        // given
        Order order = auctionOrderWithItem(NOW);
        order.cancelByLostWin(NOW);

        // when & then
        assertThat(order.isLostWinPaidInTime(instant(NOW).plusSeconds(secondsAfterDue))).isEqualTo(expected);
    }

    @Test
    void 승인된_적_없는_결제는_보증금_반환_대상으로_알리지_않는다() {
        // given
        Order order = auctionOrderWithItem(NOW);
        order.cancelByLostWin(NOW);

        // when & then
        assertThat(order.isLostWinPaidInTime(null)).isFalse();
    }

    @Test
    void 취소되지_않은_낙찰_주문과_일반_주문은_보증금_반환_대상으로_알리지_않는다() {
        assertThat(auctionOrderWithItem(NOW).isLostWinPaidInTime(instant(NOW))).isFalse();
        assertThat(canceledOrder().isLostWinPaidInTime(instant(NOW))).isFalse();
    }

    @ParameterizedTest(name = "낙찰가 {0}, 결제 금액 {1} → 보증금 {2}")
    @CsvSource({"110000.00, 99000.00, 11000", "99000, 99000.00, 0"})
    void 낙찰가에서_결제_금액을_뺀_값을_보증금으로_남긴다(BigDecimal finalPrice, BigDecimal orderPrice, long expected) {
        // given
        Order order = auctionOrderWithItem(NOW);

        // when
        order.recordAuctionDeposit(finalPrice, orderPrice);

        // then
        assertThat(order.getAuctionDepositAmount()).isEqualTo(expected);
    }

    @Test
    void 원_미만이_남는_보증금은_버리지_않고_거절한다() {
        // given
        Order order = auctionOrderWithItem(NOW);

        // when & then
        assertThatThrownBy(() -> order.recordAuctionDeposit(new BigDecimal("110000.50"), new BigDecimal("99000")))
                .isInstanceOf(ArithmeticException.class);
    }

    private Order paidAuctionOrder() {
        Order order = auctionOrderWithItem(NOW);
        order.confirm();
        order.prepareDeliveries();
        return order;
    }
}
