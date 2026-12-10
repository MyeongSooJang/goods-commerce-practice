package com.goods.notification.domain.enumtype;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 주문 결제 실패 사유와 그때 구매자에게 보여 줄 알림 문구. */
@Getter
@RequiredArgsConstructor
public enum OrderPaymentFailureReason {
    DUPLICATE_ORDER_PAYMENT("이미 처리된 주문 결제예요."),
    WALLET_NOT_FOUND("지갑 정보를 찾을 수 없어 결제에 실패했어요."),
    INSUFFICIENT_BALANCE("잔액이 부족해 결제에 실패했어요."),
    INVALID_REQUEST("요청 정보가 올바르지 않아 결제에 실패했어요."),
    INTERNAL_ERROR("일시적인 내부 오류로 결제에 실패했어요.");

    private final String notificationContent;
}
