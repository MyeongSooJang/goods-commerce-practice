package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentRefundTest {

    private final LocalDateTime requestedAt = LocalDateTime.of(2026, 12, 8, 10, 0);

    private PaymentRefund processingRefund() {
        return PaymentRefund.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                PaymentRefundType.FULL,
                PaymentRefundMethod.WALLET,
                new Money(10_000L),
                null,
                requestedAt,
                null,
                null
        );
    }

    @Test
    void 완료되지_않은_환불의_처리_시각은_수정_시각이다() {
        PaymentRefund refund = processingRefund();

        assertThat(refund.findProcessedAt()).isEqualTo(requestedAt);
    }

    @Test
    void 완료된_환불의_처리_시각은_완료_시각이다() {
        PaymentRefund refund = processingRefund();
        LocalDateTime completedAt = requestedAt.plusMinutes(5);

        refund.markSucceeded(completedAt, completedAt);

        assertThat(refund.findProcessedAt()).isEqualTo(completedAt);
    }
}
