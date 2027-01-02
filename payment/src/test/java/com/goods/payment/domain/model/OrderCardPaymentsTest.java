package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.enumtype.CardTransactionCancelScope;
import com.goods.payment.domain.enumtype.CardTransactionStatus;
import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import com.goods.payment.domain.service.IdGenerator;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderCardPaymentsTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 10, 0);

    private final UUID buyerMemberId = UUID.randomUUID();
    private final UUID cardItemId = UUID.randomUUID();
    private final UUID otherCardItemId = UUID.randomUUID();
    private final UUID walletItemId = UUID.randomUUID();

    @Test
    void 요청한_항목이_모두_카드_결제면_카드_환불이다() {
        OrderCardPayments cardPayments = cardPayments(List.of(payment(cardItemId, "key", 22_000)), List.of());

        PaymentRefundMethod method = cardPayments.resolveRefundMethod(List.of(refundItem(cardItemId, 22_000)));

        assertThat(method).isEqualTo(PaymentRefundMethod.CARD);
    }

    @Test
    void 요청한_항목이_하나도_카드_결제가_아니면_지갑_환불이다() {
        OrderCardPayments cardPayments = cardPayments(List.of(), List.of());

        PaymentRefundMethod method = cardPayments.resolveRefundMethod(List.of(refundItem(walletItemId, 5_000)));

        assertThat(method).isEqualTo(PaymentRefundMethod.WALLET);
    }

    @Test
    void 카드와_지갑으로_결제한_항목이_섞여_있으면_환불_방식을_정할_수_없다() {
        OrderCardPayments cardPayments = cardPayments(List.of(payment(cardItemId, "key", 22_000)), List.of());
        List<PaymentRefundItem> refundItems = List.of(refundItem(cardItemId, 22_000), refundItem(walletItemId, 5_000));

        assertThatThrownBy(() -> cardPayments.resolveRefundMethod(refundItems))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("섞인 환불은 지원하지 않습니다");
    }

    @Test
    void 결제_키가_모두_같으면_그_결제_키를_알려_준다() {
        OrderCardPayments cardPayments = cardPayments(
                List.of(payment(cardItemId, "key", 22_000), payment(otherCardItemId, "key", 8_000)),
                List.of()
        );

        assertThat(cardPayments.findPaymentKey()).isEqualTo("key");
    }

    @Test
    void 결제_키가_서로_다르면_알려_줄_수_없다() {
        OrderCardPayments cardPayments = cardPayments(
                List.of(payment(cardItemId, "key-1", 22_000), payment(otherCardItemId, "key-2", 8_000)),
                List.of()
        );

        assertThatThrownBy(cardPayments::findPaymentKey)
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("서로 다른 paymentKey");
    }

    @Test
    void 카드_결제_내역이_없으면_결제_키를_알려_줄_수_없다() {
        OrderCardPayments cardPayments = cardPayments(List.of(), List.of());

        assertThatThrownBy(cardPayments::findPaymentKey)
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("원본 카드 결제 내역이 필요합니다");
    }

    @Test
    void 이미_취소된_금액을_합산한다() {
        CardTransaction payment = payment(cardItemId, "key", 22_000);
        OrderCardPayments cardPayments = cardPayments(List.of(payment), List.of(cancelOf(payment, 7_000), cancelOf(payment, 3_000)));

        assertThat(cardPayments.sumCanceledAmount()).isEqualTo(new Money(10_000));
    }

    @Test
    void 다른_구매자의_결제는_취소할_수_없다() {
        OrderCardPayments cardPayments = cardPayments(List.of(payment(cardItemId, "key", 22_000)), List.of());

        assertThatThrownBy(() -> cardPayments.validateCancelable(List.of(refundItem(cardItemId, 22_000)), UUID.randomUUID()))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("구매자 회원 ID가 요청과 일치하지 않습니다");
    }

    @Test
    void 남은_결제_금액보다_많이_환불하면_취소할_수_없다() {
        CardTransaction payment = payment(cardItemId, "key", 22_000);
        OrderCardPayments cardPayments = cardPayments(List.of(payment), List.of(cancelOf(payment, 20_000)));

        assertThatThrownBy(() -> cardPayments.validateCancelable(List.of(refundItem(cardItemId, 3_000)), buyerMemberId))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("남은 결제 금액을 초과합니다");
    }

    @Test
    void 카드를_취소하면_항목마다_남은_금액이_기록된_취소_거래를_만든다() {
        CardTransaction payment = payment(cardItemId, "key", 22_000);
        OrderCardPayments cardPayments = cardPayments(List.of(payment), List.of(cancelOf(payment, 7_000)));
        UUID groupId = UUID.randomUUID();

        List<CardTransaction> cancelTransactions = cardPayments.cancel(
                refund(PaymentRefundType.PARTIAL),
                List.of(refundItem(cardItemId, 5_000)),
                new Money(5_000),
                groupId,
                new IdGenerator(),
                NOW
        );

        assertThat(cancelTransactions).hasSize(1);
        CardTransaction cancelTransaction = cancelTransactions.get(0);
        assertThat(cancelTransaction.getRelatedTransactionId()).isEqualTo(payment.getId());
        assertThat(cancelTransaction.getTransactionGroupId()).isEqualTo(groupId);
        assertThat(cancelTransaction.getTransactionStatus()).isEqualTo(CardTransactionStatus.SUCCESS);
        assertThat(cancelTransaction.getApprovedAmount()).isEqualTo(new Money(5_000));
        assertThat(cancelTransaction.getCancelScope()).isEqualTo(CardTransactionCancelScope.PARTIAL);
    }

    @Test
    void 전액_환불이면_취소_범위가_전체이다() {
        CardTransaction payment = payment(cardItemId, "key", 22_000);
        OrderCardPayments cardPayments = cardPayments(List.of(payment), List.of());

        List<CardTransaction> cancelTransactions = cardPayments.cancel(
                refund(PaymentRefundType.FULL),
                List.of(refundItem(cardItemId, 22_000)),
                new Money(22_000),
                UUID.randomUUID(),
                new IdGenerator(),
                NOW
        );

        assertThat(cancelTransactions.get(0).getCancelScope()).isEqualTo(CardTransactionCancelScope.FULL);
    }

    @Test
    void 카드사가_취소한_금액이_요청_금액과_다르면_취소_거래를_만들지_않는다() {
        OrderCardPayments cardPayments = cardPayments(List.of(payment(cardItemId, "key", 22_000)), List.of());

        assertThatThrownBy(() -> cardPayments.cancel(
                refund(PaymentRefundType.FULL),
                List.of(refundItem(cardItemId, 22_000)),
                new Money(10_000),
                UUID.randomUUID(),
                new IdGenerator(),
                NOW
        ))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("카드 취소 금액이 요청 금액과 일치하지 않습니다");
    }

    @Test
    void 카드로_결제하지_않은_항목이_섞여_있으면_카드를_취소할_수_없다() {
        OrderCardPayments cardPayments = cardPayments(List.of(payment(cardItemId, "key", 22_000)), List.of());

        assertThatThrownBy(() -> cardPayments.cancel(
                refund(PaymentRefundType.PARTIAL),
                List.of(refundItem(cardItemId, 22_000), refundItem(walletItemId, 5_000)),
                new Money(22_000),
                UUID.randomUUID(),
                new IdGenerator(),
                NOW
        ))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("원본 카드 결제 내역을 찾을 수 없습니다");
    }

    private OrderCardPayments cardPayments(List<CardTransaction> payments, List<CardTransaction> cancels) {
        return new OrderCardPayments(payments, cancels);
    }

    private CardTransaction payment(UUID orderItemId, String paymentKey, long amount) {
        CardTransaction payment = CardTransaction.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderItemId,
                buyerMemberId,
                "pg-order",
                paymentKey,
                new Money(amount),
                NOW
        );
        payment.approve(paymentKey, new Money(amount), NOW);
        return payment;
    }

    private CardTransaction cancelOf(CardTransaction payment, long amount) {
        return payment.createApprovedCancel(
                UUID.randomUUID(),
                UUID.randomUUID(),
                CardTransactionCancelScope.PARTIAL,
                new Money(amount),
                "단순 변심",
                NOW
        );
    }

    private PaymentRefundItem refundItem(UUID orderItemId, long amount) {
        return PaymentRefundItem.createRequested(UUID.randomUUID(), UUID.randomUUID(), orderItemId, new Money(amount), NOW);
    }

    private PaymentRefund refund(PaymentRefundType refundType) {
        return PaymentRefund.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                buyerMemberId,
                refundType,
                PaymentRefundMethod.CARD,
                new Money(22_000),
                "단순 변심",
                NOW,
                null,
                null
        );
    }
}
