package com.goods.notification.domain.enumtype;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 정산 지급 실패 사유와 그때 판매자에게 보여 줄 알림 문구. */
@Getter
@RequiredArgsConstructor
public enum PayoutFailureReason {
    WALLET_NOT_FOUND("지갑 정보를 찾을 수 없어 정산 지급에 실패했어요."),
    INVALID_PAYOUT_AMOUNT("지급 금액이 올바르지 않아 정산 지급에 실패했어요."),
    DUPLICATE_PAYOUT("이미 처리된 정산 지급이에요."),
    SETTLEMENT_NOT_FOUND("정산 정보를 찾을 수 없어 정산 지급에 실패했어요."),
    TEMPORARY_DB_ERROR("일시적인 데이터베이스 오류로 정산 지급에 실패했어요."),
    KAFKA_PUBLISH_ERROR("이벤트 발행 중 오류가 발생해 정산 지급에 실패했어요."),
    INTERNAL_ERROR("일시적인 내부 오류로 정산 지급에 실패했어요.");

    private final String notificationContent;
}
