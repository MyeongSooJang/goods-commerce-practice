package com.goods.product.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    CATEGORY_DEPTH_EXCEEDED(HttpStatus.BAD_REQUEST, "소분류 이하로는 카테고리를 생성할 수 없습니다"),
    CATEGORY_HAS_CHILDREN(HttpStatus.BAD_REQUEST, "하위 카테고리가 존재하여 삭제할 수 없습니다"),

    //404
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다"),
    CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "카테고리를 찾을 수 없습니다"),
    PRODUCT_IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "이미지를 찾을 수 없습니다"),

    AUCTION_STOCK_FIXED(HttpStatus.BAD_REQUEST, "경매 상품의 재고는 1개로 고정되어 있습니다"),
    NOT_AUCTION_PRODUCT(HttpStatus.BAD_REQUEST, "경매 상품이 아닙니다"),
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다"),

    //403
    SELLER_NOT_AUTHORIZED(HttpStatus.FORBIDDEN, "해당 상품에 대한 권한이 없습니다"),
    SELLER_CANNOT_CREATE_ROOT_CATEGORY(HttpStatus.FORBIDDEN, "판매자는 대분류를 생성할 수 없습니다"),
    IMAGE_NOT_OWNED_BY_PRODUCT(HttpStatus.FORBIDDEN, "해당 상품의 이미지가 아닙니다"),

    //409
    PRODUCT_ALREADY_DELETED(HttpStatus.CONFLICT, "이미 삭제된 상품입니다"),
    CATEGORY_ALREADY_DELETED(HttpStatus.CONFLICT, "이미 삭제된 카테고리입니다"),
    PRODUCT_LOCKED_BY_AUCTION(HttpStatus.CONFLICT, "경매 시작 1시간 전부터는 상품을 수정하거나 삭제할 수 없습니다"),
    PRODUCT_HAS_SCHEDULED_AUCTION(HttpStatus.CONFLICT, "예약된 경매가 있는 상품은 삭제할 수 없습니다. 경매를 먼저 취소해주세요"),
    PRODUCT_NOT_CONVERTIBLE(HttpStatus.CONFLICT, "유찰된 경매 상품만 일반 상품으로 바꿀 수 있습니다"),

    //502
    AUCTION_LOOKUP_FAILED(HttpStatus.BAD_GATEWAY, "경매 상태를 확인하지 못했습니다. 잠시 후 다시 시도해주세요");

    private final HttpStatus httpStatus;
    private final String message;
}
