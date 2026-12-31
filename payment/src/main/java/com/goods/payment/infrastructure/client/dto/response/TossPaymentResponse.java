package com.goods.payment.infrastructure.client.dto.response;

import com.goods.payment.domain.model.TossPayment;
import java.time.OffsetDateTime;
import java.util.List;

public record TossPaymentResponse(
        String paymentKey,
        String status,
        String orderId,
        Long totalAmount,
        String approvedAt,
        String method,
        TossTransferResponse transfer,
        List<TossPaymentCancelResponse> cancels
) {

    public TossPayment createTossPayment(String rawResponse) {
        List<TossPaymentCancelResponse> cancelResponses = cancels == null ? List.of() : cancels;
        return new TossPayment(
                paymentKey,
                status,
                orderId,
                totalAmount == null ? 0L : totalAmount,
                approvedAt == null ? null : OffsetDateTime.parse(approvedAt).toLocalDateTime(),
                method,
                transfer == null ? null : transfer.bankCode(),
                cancelResponses.stream()
                        .map(TossPaymentCancelResponse::createTossPaymentCancel)
                        .toList(),
                rawResponse
        );
    }
}
