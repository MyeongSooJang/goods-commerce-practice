package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.EscrowNotFoundException;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderEscrowsTest {

    private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final LocalDateTime NOW = HELD_AT.plusDays(1);

    private final UUID orderId = UUID.randomUUID();
    private final UUID sellerMemberId = UUID.randomUUID();

    @Test
    void 주문_항목마다_판매자_몫을_보관하는_에스크로를_만든다() {
        UUID firstItemId = UUID.randomUUID();
        UUID secondItemId = UUID.randomUUID();
        UUID otherSellerId = UUID.randomUUID();

        OrderEscrows orderEscrows = OrderEscrows.hold(
                orderId,
                List.of(
                        new OrderPaymentValidationItemData(firstItemId, sellerMemberId, BigDecimal.valueOf(22_000L)),
                        new OrderPaymentValidationItemData(secondItemId, otherSellerId, BigDecimal.valueOf(28_000L))
                ),
                new IdGenerator(),
                HELD_AT
        );

        assertThat(orderEscrows.findOrderItemIds()).containsExactly(firstItemId, secondItemId);
        assertThat(orderEscrows.findEscrows())
                .allMatch(escrow -> escrow.getOrderId().equals(orderId))
                .allMatch(escrow -> escrow.getEscrowStatus() == EscrowStatus.HELD);
        assertThat(orderEscrows.findEscrows().get(1).getSellerMemberId()).isEqualTo(otherSellerId);
        assertThat(orderEscrows.findEscrows().get(1).getAmount()).isEqualTo(money(28_000L));
        assertThat(orderEscrows.findEscrowIds()).hasSize(2).doesNotHaveDuplicates();
    }

    private PaymentRefundItem refundItem(UUID orderItemId, long amount) {
        return PaymentRefundItem.createRequested(UUID.randomUUID(), UUID.randomUUID(), orderItemId, new Money(amount), NOW);
    }

    private Money money(long amount) {
        return new Money(amount);
    }

    private Escrow heldEscrow(UUID orderItemId, long amount) {
        return heldEscrow(orderId, orderItemId, sellerMemberId, amount);
    }

    private Escrow heldEscrow(UUID escrowOrderId, UUID orderItemId, UUID escrowSellerMemberId, long amount) {
        return Escrow.hold(UUID.randomUUID(), escrowOrderId, orderItemId, escrowSellerMemberId, money(amount), HELD_AT);
    }

    @Test
    void 보관_중인_에스크로만_풀고_새로_푼_것을_돌려준다() {
        Escrow held = heldEscrow(UUID.randomUUID(), 22_000L);
        Escrow alreadyReleased = heldEscrow(UUID.randomUUID(), 28_000L);
        alreadyReleased.release(HELD_AT.plusHours(1));
        Escrow refunded = heldEscrow(UUID.randomUUID(), 10_000L);
        refunded.refund(money(10_000L), HELD_AT.plusHours(1));
        OrderEscrows orderEscrows = new OrderEscrows(List.of(held, alreadyReleased, refunded));

        List<Escrow> releasedEscrows = orderEscrows.release(NOW);

        assertThat(releasedEscrows).containsExactly(held);
        assertThat(held.getEscrowStatus()).isEqualTo(EscrowStatus.RELEASED);
        assertThat(held.getReleasedAt()).isEqualTo(NOW);
        assertThat(alreadyReleased.getReleasedAt()).isEqualTo(HELD_AT.plusHours(1));
        assertThat(refunded.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
    }

    @Test
    void 풀린_금액은_이미_풀려_있던_에스크로까지_더하고_환불된_것은_더하지_않는다() {
        Escrow held = heldEscrow(UUID.randomUUID(), 22_000L);
        Escrow alreadyReleased = heldEscrow(UUID.randomUUID(), 28_000L);
        alreadyReleased.release(HELD_AT.plusHours(1));
        Escrow refunded = heldEscrow(UUID.randomUUID(), 10_000L);
        refunded.refund(money(10_000L), HELD_AT.plusHours(1));
        OrderEscrows orderEscrows = new OrderEscrows(List.of(held, alreadyReleased, refunded));
        orderEscrows.release(NOW);

        assertThat(orderEscrows.findReleasedAmount()).isEqualTo(money(50_000L));
        assertThat(orderEscrows.findReleaseStatus()).isEqualTo(EscrowStatus.RELEASED);
    }

    @Test
    void 풀린_에스크로가_없으면_풀린_금액은_0이고_상태는_REFUNDED다() {
        Escrow refunded = heldEscrow(UUID.randomUUID(), 10_000L);
        refunded.refund(money(10_000L), HELD_AT.plusHours(1));
        OrderEscrows orderEscrows = new OrderEscrows(List.of(refunded));

        assertThat(orderEscrows.release(NOW)).isEmpty();
        assertThat(orderEscrows.findReleasedAmount()).isEqualTo(Money.ZERO);
        assertThat(orderEscrows.findReleaseStatus()).isEqualTo(EscrowStatus.REFUNDED);
    }

    @Test
    void 에스크로가_하나도_없으면_풀_수_없다() {
        OrderEscrows orderEscrows = new OrderEscrows(List.of());

        assertThatThrownBy(() -> orderEscrows.release(NOW))
                .isInstanceOf(EscrowNotFoundException.class);
    }

    @Test
    void 판매자_반품은_그_판매자의_보관_중인_에스크로면_항목별_남은_금액_전체를_환불_금액으로_알려_준다() {
        UUID firstItemId = UUID.randomUUID();
        UUID secondItemId = UUID.randomUUID();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(heldEscrow(firstItemId, 22_000L), heldEscrow(secondItemId, 28_000L)));

        orderEscrows.validateSellerRefundable(orderId, sellerMemberId, List.of(firstItemId, secondItemId));

        assertThat(orderEscrows.findRefundAmount(firstItemId)).isEqualTo(money(22_000L));
        assertThat(orderEscrows.findRefundAmount(secondItemId)).isEqualTo(money(28_000L));
    }

    @Test
    void 판매자_반품은_에스크로가_없는_주문_항목이면_거절된다() {
        UUID missingOrderItemId = UUID.randomUUID();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(heldEscrow(UUID.randomUUID(), 22_000L)));

        assertThatThrownBy(() -> orderEscrows.validateSellerRefundable(orderId, sellerMemberId, List.of(missingOrderItemId)))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("주문 항목에 대한 에스크로를 찾을 수 없습니다. orderItemId=" + missingOrderItemId);
    }

    @Test
    void 판매자_반품은_다른_주문의_에스크로면_거절된다() {
        UUID orderItemId = UUID.randomUUID();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(heldEscrow(UUID.randomUUID(), orderItemId, sellerMemberId, 22_000L)));

        assertThatThrownBy(() -> orderEscrows.validateSellerRefundable(orderId, sellerMemberId, List.of(orderItemId)))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("주문 항목의 에스크로와 주문 ID가 일치하지 않습니다. orderItemId=" + orderItemId);
    }

    @Test
    void 판매자_반품은_다른_판매자의_에스크로면_거절된다() {
        UUID orderItemId = UUID.randomUUID();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(heldEscrow(orderId, orderItemId, UUID.randomUUID(), 22_000L)));

        assertThatThrownBy(() -> orderEscrows.validateSellerRefundable(orderId, sellerMemberId, List.of(orderItemId)))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("해당 주문 항목에 대한 판매자 권한이 없습니다. orderItemId=" + orderItemId);
    }

    @Test
    void 판매자_반품은_이미_구매확정된_에스크로면_거절된다() {
        UUID orderItemId = UUID.randomUUID();
        Escrow released = heldEscrow(orderItemId, 22_000L);
        released.release(HELD_AT.plusHours(1));
        OrderEscrows orderEscrows = new OrderEscrows(List.of(released));

        assertThatThrownBy(() -> orderEscrows.validateSellerRefundable(orderId, sellerMemberId, List.of(orderItemId)))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("판매자 환불은 구매 확정 전 상태에서만 가능합니다.");
    }

    @Test
    void 주문_항목별로_남은_금액_전체를_환불한다() {
        UUID firstItemId = UUID.randomUUID();
        UUID secondItemId = UUID.randomUUID();
        Escrow first = heldEscrow(firstItemId, 22_000L);
        Escrow second = heldEscrow(secondItemId, 28_000L);
        OrderEscrows orderEscrows = new OrderEscrows(List.of(first, second));

        List<Escrow> refundedEscrows = orderEscrows.refund(
                orderId,
                List.of(refundItem(firstItemId, 22_000L), refundItem(secondItemId, 28_000L)),
                NOW);

        assertThat(refundedEscrows).containsExactlyInAnyOrder(first, second);
        assertThat(first.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(second.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
    }

    @Test
    void 하나라도_환불할_수_없으면_다른_에스크로도_바뀌지_않는다() {
        UUID okItemId = UUID.randomUUID();
        UUID wrongAmountItemId = UUID.randomUUID();
        Escrow ok = heldEscrow(okItemId, 22_000L);
        Escrow wrongAmount = heldEscrow(wrongAmountItemId, 28_000L);
        OrderEscrows orderEscrows = new OrderEscrows(List.of(ok, wrongAmount));
        List<PaymentRefundItem> refundLines = List.of(
                refundItem(okItemId, 22_000L),
                refundItem(wrongAmountItemId, 10_000L)
        );

        assertThatThrownBy(() -> orderEscrows.refund(orderId, refundLines, NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("에스크로는 남은 금액 전체만 환불할 수 있습니다.");
        assertThat(ok.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(ok.getAmount()).isEqualTo(money(22_000L));
    }

    @Test
    void 보관_중인_에스크로가_없으면_환불할_수_없다() {
        UUID orderItemId = UUID.randomUUID();
        Escrow released = heldEscrow(orderItemId, 22_000L);
        released.release(HELD_AT.plusHours(1));
        OrderEscrows orderEscrows = new OrderEscrows(List.of(released));

        assertThatThrownBy(() -> orderEscrows.refund(orderId, List.of(refundItem(orderItemId, 22_000L)), NOW))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_ORDER_PAYMENT_REQUEST);
    }

    @Test
    void 다른_주문의_에스크로는_환불할_수_없다() {
        UUID orderItemId = UUID.randomUUID();
        Escrow otherOrderEscrow = heldEscrow(UUID.randomUUID(), orderItemId, sellerMemberId, 22_000L);
        OrderEscrows orderEscrows = new OrderEscrows(List.of(otherOrderEscrow));

        assertThatThrownBy(() -> orderEscrows.refund(orderId, List.of(refundItem(orderItemId, 22_000L)), NOW))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("에스크로의 주문 ID가 요청과 일치하지 않습니다.");
        assertThat(otherOrderEscrow.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 환불을_요청한_주문_항목의_에스크로가_없으면_환불할_수_없다() {
        UUID existingItemId = UUID.randomUUID();
        UUID missingItemId = UUID.randomUUID();
        Escrow existing = heldEscrow(existingItemId, 22_000L);
        OrderEscrows orderEscrows = new OrderEscrows(List.of(existing));
        List<PaymentRefundItem> refundLines = List.of(
                refundItem(existingItemId, 22_000L),
                refundItem(missingItemId, 1_000L)
        );

        assertThatThrownBy(() -> orderEscrows.refund(orderId, refundLines, NOW))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("주문 항목에 대한 보관 상태 에스크로를 찾을 수 없습니다. orderItemId=" + missingItemId);
        assertThat(existing.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 환불을_시작하면_주문_항목의_에스크로를_처리_중으로_바꾸고_시작한_것을_돌려준다() {
        UUID firstItemId = UUID.randomUUID();
        Escrow first = heldEscrow(firstItemId, 22_000L);
        Escrow second = heldEscrow(UUID.randomUUID(), 28_000L);
        OrderEscrows orderEscrows = new OrderEscrows(List.of(first, second));

        List<Escrow> startedEscrows = orderEscrows.startRefund(orderId, List.of(refundItem(firstItemId, 22_000L)));

        assertThat(startedEscrows).containsExactly(first);
        assertThat(first.getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
        assertThat(second.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 이미_환불이_처리_중인_항목은_환불을_다시_시작할_수_없다() {
        UUID orderItemId = UUID.randomUUID();
        Escrow escrow = heldEscrow(orderItemId, 22_000L);
        escrow.startRefund();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(escrow));

        assertThatThrownBy(() -> orderEscrows.startRefund(orderId, List.of(refundItem(orderItemId, 22_000L))))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("처리 중");
    }

    @Test
    void 하나라도_환불을_시작할_수_없으면_다른_에스크로도_처리_중으로_바뀌지_않는다() {
        UUID okItemId = UUID.randomUUID();
        UUID processingItemId = UUID.randomUUID();
        Escrow ok = heldEscrow(okItemId, 22_000L);
        Escrow processing = heldEscrow(processingItemId, 28_000L);
        processing.startRefund();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(ok, processing));
        List<PaymentRefundItem> refundLines = List.of(
                refundItem(okItemId, 22_000L),
                refundItem(processingItemId, 28_000L)
        );

        assertThatThrownBy(() -> orderEscrows.startRefund(orderId, refundLines))
                .isInstanceOf(InvalidOrderPaymentRequestException.class);

        assertThat(ok.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 처리_중인_에스크로의_환불을_끝내면_REFUNDED가_된다() {
        UUID orderItemId = UUID.randomUUID();
        Escrow escrow = heldEscrow(orderItemId, 22_000L);
        escrow.startRefund();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(escrow));

        List<Escrow> refundedEscrows = orderEscrows.refund(orderId, List.of(refundItem(orderItemId, 22_000L)), NOW);

        assertThat(refundedEscrows).containsExactly(escrow);
        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
    }

    @Test
    void 환불을_되돌리면_처리_중인_에스크로만_보관_상태로_돌아간다() {
        Escrow processing = heldEscrow(UUID.randomUUID(), 22_000L);
        processing.startRefund();
        Escrow held = heldEscrow(UUID.randomUUID(), 28_000L);
        OrderEscrows orderEscrows = new OrderEscrows(List.of(processing, held));

        List<Escrow> canceledEscrows = orderEscrows.cancelRefund();

        assertThat(canceledEscrows).containsExactly(processing);
        assertThat(processing.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(held.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 환불이_처리_중인_에스크로가_있으면_구매확정으로_풀_수_없고_다른_에스크로도_바뀌지_않는다() {
        Escrow held = heldEscrow(UUID.randomUUID(), 22_000L);
        Escrow processing = heldEscrow(UUID.randomUUID(), 28_000L);
        processing.startRefund();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(held, processing));

        assertThatThrownBy(() -> orderEscrows.release(NOW))
                .isInstanceOf(IllegalStateException.class);

        assertThat(held.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(processing.getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
    }

    @Test
    void 판매자_반품은_환불이_처리_중인_에스크로면_거절된다() {
        UUID orderItemId = UUID.randomUUID();
        Escrow escrow = heldEscrow(orderItemId, 22_000L);
        escrow.startRefund();
        OrderEscrows orderEscrows = new OrderEscrows(List.of(escrow));

        assertThatThrownBy(() -> orderEscrows.validateSellerRefundable(orderId, sellerMemberId, List.of(orderItemId)))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("처리 중");
    }
}
