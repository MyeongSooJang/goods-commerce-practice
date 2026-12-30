package com.goods.order.domain.enumtype;

public enum ReturnRequestStatus {
    REQUESTED,        // 반품 요청됨
    PICKUP_REQUESTED, // 수거 요청됨
    PICKED_UP,        // 수거 완료
    RECEIVED,         // 입고 완료
    REFUND_PROCESSING, // 검수 통과, 환불 결과 대기
    COMPLETED,        // 반품 완료
    FAILED,           // 반품 실패
}
