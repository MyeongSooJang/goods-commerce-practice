package com.goods.payment.common.exception;

/**
 * 요청한 출금 요청을 찾지 못했을 때 사용하는 예외다.
 */
public class WithdrawRequestNotFoundException extends CustomException {

    public WithdrawRequestNotFoundException() {
        super(ErrorCode.WITHDRAW_REQUEST_NOT_FOUND);
    }
}
