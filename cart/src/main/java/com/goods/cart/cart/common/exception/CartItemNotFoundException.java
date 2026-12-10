package com.goods.cart.cart.common.exception;

public class CartItemNotFoundException extends CustomException {

    public CartItemNotFoundException() {
        super(ErrorCode.CART_ITEM_NOT_FOUND);
    }
}
