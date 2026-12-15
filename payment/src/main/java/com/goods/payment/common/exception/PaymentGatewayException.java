package com.goods.payment.common.exception;

/**
 * 외부 결제 게이트웨이 호출 또는 응답 해석 실패를 나타내는 공통 예외다.
 */
public class PaymentGatewayException extends CustomException {

    private final Integer httpStatus;
    private final String responseBody;

    public PaymentGatewayException(String message) {
        super(ErrorCode.PAYMENT_GATEWAY_ERROR, message);
        this.httpStatus = null;
        this.responseBody = null;
    }

    public PaymentGatewayException(String message, Throwable cause) {
        super(ErrorCode.PAYMENT_GATEWAY_ERROR, message, cause);
        this.httpStatus = null;
        this.responseBody = null;
    }

    public PaymentGatewayException(String message,
                                   int httpStatus,
                                   String responseBody,
                                   Throwable cause)
    {
        super(ErrorCode.PAYMENT_GATEWAY_ERROR, message, cause);
        this.httpStatus = httpStatus;
        this.responseBody = responseBody;
    }

    public boolean hasResponse() {
        return httpStatus != null && responseBody != null;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getResponseBody() {
        return responseBody;
    }
}
