package com.goods.payment.application.dto;

public record SellerPendingFundsResult(
        boolean hasPendingIncome,
        boolean hasPendingWithdrawRequest
) {
}
