package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderPaymentLinesTest {

    private final OrderPaymentLines lines = new OrderPaymentLines(List.of(line(7_000L), line(5_000L)));

    @Test
    void 항목_금액_합계가_주문_금액과_같으면_결제할_수_있다() {
        assertThatCode(() -> lines.validatePayableAmount(new Money(12_000))).doesNotThrowAnyException();
    }

    @Test
    void 항목_금액_합계가_주문_금액과_다르면_결제할_수_없다() {
        assertThatThrownBy(() -> lines.validatePayableAmount(new Money(11_999)))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("합계와 주문 금액이 일치해야 합니다");
    }

    @Test
    void 주문_금액이_0이면_결제할_수_없다() {
        assertThatThrownBy(() -> lines.validatePayableAmount(Money.ZERO))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessageContaining("주문 금액은 0보다 커야 합니다");
    }

    private OrderPaymentValidationItemData line(long amount) {
        return new OrderPaymentValidationItemData(UUID.randomUUID(), UUID.randomUUID(), amount);
    }
}
