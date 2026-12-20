package com.goods.payment.domain.model;

public record CardFailureReason(String value) {

    private static final String DEFAULT_REASON = "카드 결제 승인 처리에 실패했습니다.";

    public CardFailureReason {
        if (value == null || value.isBlank()) {
            value = DEFAULT_REASON;
        }
    }
}
