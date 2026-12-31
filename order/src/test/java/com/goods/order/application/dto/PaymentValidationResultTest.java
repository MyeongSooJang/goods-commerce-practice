package com.goods.order.application.dto;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.model.OrderProduct;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;

class PaymentValidationResultTest {

    @Test
    void 결제_검증_금액은_payment가_읽을_수_있는_원_단위_정수로_돌려준다() {
        // given
        OrderProduct product = product(UUID.randomUUID(), new BigDecimal("6500.00"), 2, ProductOrderStatus.ORDERABLE);
        Order order = order(UUID.randomUUID(), product);

        // when
        PaymentValidationResult result = PaymentValidationResult.from(order);

        // then
        assertThat(result.totalAmount()).hasToString("13000");
        assertThat(result.items().getFirst().lineAmount()).hasToString("13000");
    }
}
