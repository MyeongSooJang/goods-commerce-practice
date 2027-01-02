package com.goods.order.application.dto;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.model.OrderProduct;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;

class PaymentValidationResultTest {

    @Test
    void 결제_검증_금액은_단가에_수량을_곱한_금액이다() {
        // given
        OrderProduct product = product(UUID.randomUUID(), 6_500, 2, ProductOrderStatus.ORDERABLE);
        Order order = order(UUID.randomUUID(), product);

        // when
        PaymentValidationResult result = PaymentValidationResult.from(order);

        // then
        assertThat(result.totalAmount()).isEqualTo(13_000);
        assertThat(result.items().getFirst().lineAmount()).isEqualTo(13_000);
    }
}
