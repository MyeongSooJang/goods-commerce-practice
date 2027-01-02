package com.goods.order.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "COMMON_400_1", "잘못된 입력입니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_500_1", "내부 서버 오류입니다."),
    EXTERNAL_SERVICE_ERROR(HttpStatus.BAD_GATEWAY, "COMMON_502_1", "외부 서비스 호출 중 오류가 발생했습니다."),

    ACCESS_DENIED(HttpStatus.FORBIDDEN, "COMMON_403_1", "접근 권한이 없습니다."),

    // 상품
    PRODUCT_NOT_ORDERABLE(HttpStatus.BAD_REQUEST, "PRODUCT_400_1", "주문할 수 없는 상품입니다."),
    INSUFFICIENT_STOCK(HttpStatus.BAD_REQUEST, "PRODUCT_400_2", "재고가 부족합니다."),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "PRODUCT_404_1", "상품이 존재하지 않습니다."),

    // 주문
    DUPLICATE_PRODUCT_REQUEST(HttpStatus.BAD_REQUEST, "ORDER_400_1", "상품이 중복되었습니다."),
    ORDER_CANNOT_CONFIRM(HttpStatus.BAD_REQUEST, "ORDER_400_2", "배송 완료 상태의 주문만 구매 확정할 수 있습니다."),
    ORDER_ITEM_CANNOT_CONFIRM(HttpStatus.BAD_REQUEST, "ORDER_400_3", "배송 완료 상태의 상품만 구매 확정할 수 있습니다."),
    ORDER_ITEM_NOT_CLAIMABLE(HttpStatus.BAD_REQUEST, "ORDER_400_4", "취소/반품이 불가능한 상태입니다."),
    RETURN_NOT_INSPECTABLE(HttpStatus.BAD_REQUEST, "ORDER_400_5", "검수 가능한 상태가 아닙니다."),
    INVALID_INSPECTION_REQUEST(HttpStatus.BAD_REQUEST, "ORDER_400_6", "검수 요청 값이 유효하지 않습니다."),
    ORDER_FORBIDDEN(HttpStatus.FORBIDDEN, "ORDER_403_1", "해당 주문에 대한 권한이 없습니다."),
    ORDER_NOT_AWAITING_PAYMENT(HttpStatus.CONFLICT, "ORDER_409_1", "결제를 기다리는 주문이 아닙니다."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_404_1", "주문이 존재하지 않습니다."),
    ORDER_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_404_2", "주문 상품이 존재하지 않습니다."),
    RETURN_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_404_3", "반품 요청이 존재하지 않습니다."),
    RETURN_ALREADY_REQUESTED(HttpStatus.CONFLICT, "ORDER_409_2", "이미 반품이 신청된 상품입니다."),
    AUCTION_PAYMENT_OVERDUE(HttpStatus.CONFLICT, "ORDER_409_3", "경매 결제 기한이 지났습니다."),
    AUCTION_DEPOSIT_FORFEIT_NOT_ACKNOWLEDGED(HttpStatus.CONFLICT, "ORDER_409_4", "발송 전에 취소하면 보증금을 돌려받을 수 없습니다. 안내를 확인한 뒤 다시 시도해 주세요."),

    // 배송
    DELIVERY_NOT_FOUND(HttpStatus.NOT_FOUND, "DELIVERY_404_1", "배송이 존재하지 않습니다."),
    COURIER_NOT_FOUND(HttpStatus.BAD_REQUEST, "DELIVERY_400_2", "지원하지 않는 택배사 코드입니다."),
    CANCELED_ITEM_NOT_SHIPPABLE(HttpStatus.CONFLICT, "DELIVERY_409_1", "취소 중이거나 취소된 상품은 발송할 수 없습니다."),

    // 결제
    INVALID_PAYMENT_STATUS(HttpStatus.BAD_REQUEST, "PAYMENT_400_1", "유효하지 않은 결제 상태입니다."),
    INVALID_PAYMENT_AMOUNT(HttpStatus.CONFLICT, "PAYMENT_409_1", "결제 금액이 주문 금액과 일치하지 않습니다."),
    PAYMENT_FAILED(HttpStatus.CONFLICT, "PAYMENT_409_2", "결제에 실패했습니다."),
    REFUND_FAILED(HttpStatus.CONFLICT, "PAYMENT_409_3", "환불 처리에 실패했습니다."),
    PAYMENT_REFUND_NOT_RETRYABLE(HttpStatus.CONFLICT, "PAYMENT_409_4", "다시 요청할 수 있는 거절된 환불이 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
