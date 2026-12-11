package com.goods.payment.application.dto;

/**
 * 판매자 탈퇴 검사에 쓰는 결제 쪽 상태다. 정산 대기 금액과 처리 중인 출금이 있는지 알려 준다.
 */
public record SellerWithdrawalSummaryResult(
        boolean hasPendingIncome,
        boolean hasPendingWithdrawRequest
) {
}
