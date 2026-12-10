package com.goods.cart.wish.common.exception;

public class WishNotFoundException extends CustomException {

    public WishNotFoundException() {
        super(ErrorCode.WISH_NOT_FOUND);
    }
}
