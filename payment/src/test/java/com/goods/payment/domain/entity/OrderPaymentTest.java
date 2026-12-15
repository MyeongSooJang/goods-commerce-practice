package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import com.goods.payment.domain.enumtype.OrderPaymentStatus;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderPaymentTest {

    private final UUID buyerMemberId = UUID.randomUUID();

    private OrderPayment orderPaidBy(UUID paidBuyerMemberId) {
        return OrderPayment.createSucceeded(
                UUID.randomUUID(),
                UUID.randomUUID(),
                paidBuyerMemberId,
                new Money(50_000L),
                OrderPaymentMethod.WALLET,
                LocalDateTime.of(2026, 12, 8, 10, 0)
        );
    }

    @Test
    void 환불이_없으면_결제_성공_상태가_된다() {
        OrderPayment orderPayment = orderPaidBy(buyerMemberId);

        orderPayment.markRefundStatusByTotalRefundedAmount(Money.ZERO, LocalDateTime.of(2026, 12, 9, 10, 0));

        assertThat(orderPayment.getPaymentStatus()).isEqualTo(OrderPaymentStatus.SUCCEEDED);
    }

    @Test
    void 일부만_환불하면_부분_환불_상태가_된다() {
        OrderPayment orderPayment = orderPaidBy(buyerMemberId);

        orderPayment.markRefundStatusByTotalRefundedAmount(new Money(20_000L), LocalDateTime.of(2026, 12, 9, 10, 0));

        assertThat(orderPayment.getPaymentStatus()).isEqualTo(OrderPaymentStatus.PARTIAL_REFUNDED);
    }

    @Test
    void 전액_환불하면_환불_상태가_된다() {
        OrderPayment orderPayment = orderPaidBy(buyerMemberId);

        orderPayment.markRefundStatusByTotalRefundedAmount(new Money(50_000L), LocalDateTime.of(2026, 12, 9, 10, 0));

        assertThat(orderPayment.getPaymentStatus()).isEqualTo(OrderPaymentStatus.REFUNDED);
    }

    @Test
    void 결제_금액보다_많이_환불하면_거절된다() {
        OrderPayment orderPayment = orderPaidBy(buyerMemberId);

        assertThatThrownBy(() -> orderPayment.markRefundStatusByTotalRefundedAmount(
                new Money(50_001L), LocalDateTime.of(2026, 12, 9, 10, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 결제한_구매자가_요청하면_구매자_확인을_통과한다() {
        OrderPayment orderPayment = orderPaidBy(buyerMemberId);

        assertThatCode(() -> orderPayment.validateBuyer(buyerMemberId)).doesNotThrowAnyException();
    }

    @Test
    void 결제하지_않은_구매자가_요청하면_구매자_확인에서_거절된다() {
        OrderPayment orderPayment = orderPaidBy(buyerMemberId);

        assertThatThrownBy(() -> orderPayment.validateBuyer(UUID.randomUUID()))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_ORDER_PAYMENT_REQUEST);
    }
}
