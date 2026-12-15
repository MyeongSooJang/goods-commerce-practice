package com.goods.payment.infrastructure.client.dto.response;

import com.goods.payment.domain.model.TossPaymentCancel;
import java.time.OffsetDateTime;
import java.util.Objects;

public record TossPaymentCancelResponse(
        Long cancelAmount,
        String canceledAt,
        String transactionKey,
        String cancelStatus
) {

    public TossPaymentCancel createTossPaymentCancel() {
        return new TossPaymentCancel(
                Objects.requireNonNull(cancelAmount, "Toss cancel response is missing cancelAmount."),
                canceledAt == null ? null : OffsetDateTime.parse(canceledAt).toLocalDateTime(),
                transactionKey,
                cancelStatus
        );
    }
}
