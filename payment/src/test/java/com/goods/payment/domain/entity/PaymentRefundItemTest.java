package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.enumtype.PaymentRefundItemStatus;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentRefundItemTest {

    private final LocalDateTime requestedAt = LocalDateTime.of(2026, 12, 8, 10, 0);
    private final LocalDateTime failedAt = LocalDateTime.of(2026, 12, 8, 11, 0);

    private PaymentRefundItem requestedItem() {
        return PaymentRefundItem.createRequested(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), new Money(10_000L), requestedAt);
    }

    @Test
    void 실패_사유를_주면_그대로_기록한다() {
        PaymentRefundItem item = requestedItem();

        item.markFailed("카드 취소 거절", failedAt);

        assertThat(item.getStatus()).isEqualTo(PaymentRefundItemStatus.FAILED);
        assertThat(item.getFailureReason()).isEqualTo("카드 취소 거절");
    }

    @Test
    void 실패_사유가_없으면_기본_사유를_기록한다() {
        PaymentRefundItem item = requestedItem();

        item.markFailed(null, failedAt);

        assertThat(item.getFailureReason()).isEqualTo("refund processing failed");
    }

    @Test
    void 실패_사유가_공백이면_기본_사유를_기록한다() {
        PaymentRefundItem item = requestedItem();

        item.markFailed("  ", failedAt);

        assertThat(item.getFailureReason()).isEqualTo("refund processing failed");
    }
}
