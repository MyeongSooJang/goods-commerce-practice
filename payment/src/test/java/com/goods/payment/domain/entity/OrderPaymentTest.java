package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import java.math.BigDecimal;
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
                BigDecimal.valueOf(50_000L),
                OrderPaymentMethod.WALLET,
                LocalDateTime.of(2026, 12, 8, 10, 0)
        );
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
