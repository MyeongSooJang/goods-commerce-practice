package com.goods.order.application.port.dto.response;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentResultTest {

    private final Order order = order(UUID.randomUUID(), product(UUID.randomUUID(), 1_000, 1));

    @Test
    void 주문_금액만큼_결제에_성공했으면_통과한다() {
        PaymentResult result = new PaymentResult(order.getOrderId(), new BigDecimal("1000"), PaymentStatus.SUCCESS, null);

        assertThatCode(() -> result.validatePaid(order)).doesNotThrowAnyException();
    }

    @Test
    void 결제_상태가_실패면_거절한다() {
        assertPaymentFailed(new PaymentResult(order.getOrderId(), null, PaymentStatus.FAILED, "잔액 부족"));
    }

    @Test
    void 결제된_금액이_주문_금액과_다르면_거절한다() {
        assertPaymentFailed(new PaymentResult(order.getOrderId(), new BigDecimal("999"), PaymentStatus.SUCCESS, null));
    }

    @Test
    void 다른_주문의_결제_결과면_거절한다() {
        assertPaymentFailed(new PaymentResult(UUID.randomUUID(), new BigDecimal("1000"), PaymentStatus.SUCCESS, null));
    }

    private void assertPaymentFailed(PaymentResult result) {
        assertThatThrownBy(() -> result.validatePaid(order))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYMENT_FAILED);
    }
}
