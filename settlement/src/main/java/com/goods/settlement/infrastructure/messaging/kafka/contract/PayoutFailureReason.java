package com.goods.settlement.infrastructure.messaging.kafka.contract;

/**
 * payment -> settlement 지급 결과 실패 사유 표준 코드(contract)다.
 * 재시도 가능 여부는 {@link com.goods.settlement.domain.enumtype.PayoutFailureReason}가 정한다.
 */
public enum PayoutFailureReason {
    WALLET_NOT_FOUND,
    INVALID_PAYOUT_AMOUNT,
    DUPLICATE_PAYOUT,
    SETTLEMENT_NOT_FOUND,
    TEMPORARY_DB_ERROR,
    KAFKA_PUBLISH_ERROR,
    INTERNAL_ERROR
}
