package com.goods.payment.domain.model;

import com.goods.payment.domain.service.TossPaymentConfirmation;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public record TossPayment(
        String paymentKey,
        String status,
        String orderId,
        long totalAmount,
        LocalDateTime approvedAt,
        String method,
        String transferBankCode,
        List<TossPaymentCancel> cancels,
        String rawResponse
) {

    private static final String DONE = "DONE";
    private static final String CANCELED = "CANCELED";
    private static final Set<String> NEVER_APPROVED = Set.of("ABORTED", "EXPIRED");

    public TossPayment {
        cancels = cancels == null ? List.of() : List.copyOf(cancels);
    }

    public boolean isApproved() {
        return DONE.equals(status);
    }

    public boolean isNeverApproved() {
        return NEVER_APPROVED.contains(status);
    }

    public boolean isCanceledPaymentOf(String requestedOrderId) {
        return CANCELED.equals(status) && requestedOrderId.equals(orderId);
    }

    public boolean isUndetermined() {
        return !isApproved() && !isNeverApproved();
    }

    public TossPaymentConfirmation createConfirmation() {
        if (!isApproved()) {
            throw new IllegalStateException("승인 완료 상태가 아닌 토스 결제입니다. status=" + status);
        }
        return new TossPaymentConfirmation(
                paymentKey,
                orderId,
                totalAmount,
                approvedAt,
                method,
                transferBankCode,
                null,
                rawResponse
        );
    }

    public Money findCanceledAmount() {
        return cancels.stream()
                .filter(TossPaymentCancel::isDone)
                .map(cancel -> new Money(cancel.cancelAmount()))
                .reduce(Money.ZERO, Money::plus);
    }

    public LocalDateTime findLastCanceledAt() {
        return cancels.stream()
                .filter(TossPaymentCancel::isDone)
                .map(TossPaymentCancel::canceledAt)
                .max(Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalStateException("완료된 카드 취소가 없습니다."));
    }
}
