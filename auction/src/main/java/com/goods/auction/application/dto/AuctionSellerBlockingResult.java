package com.goods.auction.application.dto;

/** 판매자에게 끝나지 않은 경매가 상태별로 있는지. 회원 탈퇴 가능 여부 판단에 쓴다. */
public record AuctionSellerBlockingResult(
        boolean waiting,
        boolean ongoing,
        boolean pendingPayment
) {
}
