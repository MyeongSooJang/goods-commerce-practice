package com.goods.order.application.dto;

import com.goods.order.domain.entity.Order;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentValidationResultTest {

    @Test
    void 결제_검증_금액은_payment가_읽을_수_있는_원_단위_정수로_돌려준다() {
        // given
        Order order = Order.create("20260101000001", UUID.randomUUID(), "주소", "상세", "12345", "수령인", "01000000000", "상품", null, 1);
        order.addItem(UUID.randomUUID(), UUID.randomUUID(), "상품", new BigDecimal("6500.00"), 2, null);

        // when
        PaymentValidationResult result = PaymentValidationResult.from(order);

        // then
        assertThat(result.totalAmount()).hasToString("13000");
        assertThat(result.items().getFirst().lineAmount()).hasToString("13000");
    }
}
