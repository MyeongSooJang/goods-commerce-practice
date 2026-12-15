package com.goods.payment.domain.model;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

public record TossPayment(
        String paymentKey,
        List<TossPaymentCancel> cancels
) {

    public TossPayment {
        cancels = cancels == null ? List.of() : List.copyOf(cancels);
    }

    public long findCanceledAmount() {
        return cancels.stream()
                .filter(TossPaymentCancel::isDone)
                .mapToLong(TossPaymentCancel::cancelAmount)
                .sum();
    }

    public LocalDateTime findLastCanceledAt() {
        return cancels.stream()
                .filter(TossPaymentCancel::isDone)
                .map(TossPaymentCancel::canceledAt)
                .max(Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalStateException("완료된 카드 취소가 없습니다."));
    }
}
