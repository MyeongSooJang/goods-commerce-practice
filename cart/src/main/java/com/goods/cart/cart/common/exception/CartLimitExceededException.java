package com.goods.cart.cart.common.exception;

public class CartLimitExceededException extends CustomException {

    public CartLimitExceededException() {
        super(ErrorCode.CART_LIMIT_EXCEEDED);
    }
}
