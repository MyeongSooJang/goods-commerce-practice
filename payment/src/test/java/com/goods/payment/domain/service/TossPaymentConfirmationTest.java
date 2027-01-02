package com.goods.payment.domain.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ChargeConfirmationMismatchException;
import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class TossPaymentConfirmationTest {

    private final TossPaymentConfirmation confirmation = new TossPaymentConfirmation(
            "key", "order-1", 10_000, LocalDateTime.of(2027, 1, 1, 12, 0), "카드", null, null, "{}");

    @Test
    void 승인_금액이_요청_금액과_같으면_카드_결제를_인정한다() {
        assertThatCode(() -> confirmation.validateCardPayment("order-1", new Money(10_000)))
                .doesNotThrowAnyException();
    }

    @Test
    void 승인_금액이_요청_금액과_다르면_카드_결제를_거절한다() {
        assertThatThrownBy(() -> confirmation.validateCardPayment("order-1", new Money(9_999)))
                .isInstanceOf(InvalidCardPaymentRequestException.class)
                .hasMessageContaining("결제 금액이 요청 금액과 일치하지 않습니다");
    }

    @Test
    void 승인_금액이_요청_금액과_다르면_충전을_거절한다() {
        assertThatThrownBy(() -> confirmation.validateChargeConfirmation("key", "order-1", new Money(9_999)))
                .isInstanceOf(ChargeConfirmationMismatchException.class)
                .hasMessageContaining("충전 요청 금액과 일치하지 않습니다");
    }
}
