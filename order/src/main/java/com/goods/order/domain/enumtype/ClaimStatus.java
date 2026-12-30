package com.goods.order.domain.enumtype;

public enum ClaimStatus {
    REQUESTED,  // 요청됨
    APPROVED,   // 승인됨
    REFUND_PROCESSING, // 환불 결과 대기
    REJECTED,   // 반려됨
    COMPLETED,  // 완료됨
}
