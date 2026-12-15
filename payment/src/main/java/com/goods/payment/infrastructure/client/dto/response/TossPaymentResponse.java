package com.goods.payment.infrastructure.client.dto.response;

import com.goods.payment.domain.model.TossPayment;
import java.util.List;

public record TossPaymentResponse(
        String paymentKey,
        List<TossPaymentCancelResponse> cancels
) {

    public TossPayment createTossPayment() {
        List<TossPaymentCancelResponse> cancelResponses = cancels == null ? List.of() : cancels;
        return new TossPayment(
                paymentKey,
                cancelResponses.stream()
                        .map(TossPaymentCancelResponse::createTossPaymentCancel)
                        .toList()
        );
    }
}
