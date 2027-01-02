package com.goods.auction.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다"),

    // Application
    AUCTION_NOT_FOUND(HttpStatus.NOT_FOUND, "경매를 찾을 수 없습니다"),
    BID_NOT_FOUND(HttpStatus.NOT_FOUND, "입찰을 찾을 수 없습니다"),

    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다"),
    PRODUCT_LOOKUP_FAILED(HttpStatus.BAD_GATEWAY, "상품 정보를 확인하지 못했습니다. 잠시 후 다시 시도해주세요"),

    // Domain
    NOT_PRODUCT_SELLER(HttpStatus.FORBIDDEN, "본인이 등록한 상품만 경매에 올릴 수 있습니다"),
    NOT_AUCTION_PRODUCT(HttpStatus.BAD_REQUEST, "경매 상품만 경매에 올릴 수 있습니다"),
    PRODUCT_NOT_ON_SALE(HttpStatus.CONFLICT, "판매 중인 상품만 경매에 올릴 수 있습니다"),
    PRODUCT_ALREADY_IN_AUCTION(HttpStatus.CONFLICT, "이미 경매가 진행 중인 상품입니다"),
    AUCTION_NOT_ONGOING(HttpStatus.CONFLICT, "진행 중인 경매가 아닙니다"),
    SELF_BID_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "자신의 경매에는 입찰할 수 없습니다"),
    HIGHEST_BIDDER_CANNOT_REBID(HttpStatus.BAD_REQUEST, "현재 최고 입찰자는 재입찰할 수 없습니다"),
    PENDING_BID_EXISTS(HttpStatus.CONFLICT, "확인 중인 입찰이 있습니다. 결과가 나온 뒤 다시 입찰해주세요"),
    BID_INCREMENT_NOT_MET(HttpStatus.BAD_REQUEST, "입찰가는 이전가와 최소 입찰 단위의 합 이상이어야 합니다"),
    BID_BELOW_START_PRICE(HttpStatus.BAD_REQUEST, "입찰가는 시작가 이상이어야 합니다"),
    BID_PRICE_UNIT_NOT_MET(HttpStatus.BAD_REQUEST, "입찰가는 입찰 단위의 배수여야 합니다"),
    INVALID_BID_PRICE(HttpStatus.BAD_REQUEST, "입찰가는 0보다 커야 합니다"),
    BID_NOT_ACTIVE(HttpStatus.CONFLICT, "활성 상태의 입찰이 아닙니다"),
    NOT_AUCTION_SELLER(HttpStatus.FORBIDDEN, "경매를 등록한 판매자가 아닙니다"),
    AUCTION_NOT_CANCELABLE(HttpStatus.CONFLICT, "경매는 시작 1시간 전까지만 취소할 수 있습니다"),
    NOT_AUCTION_WINNER(HttpStatus.FORBIDDEN, "이 경매의 낙찰자가 아닙니다"),
    AUCTION_NOT_PENDING_PAYMENT(HttpStatus.CONFLICT, "결제 대기 중인 경매가 아닙니다");

    private final HttpStatus httpStatus;
    private final String message;
}
