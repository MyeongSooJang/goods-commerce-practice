package com.goods.cart.wish.common.exception;

public class MemberNotAuthorizedException extends CustomException {

    public MemberNotAuthorizedException() {
        super(ErrorCode.MEMBER_NOT_AUTHORIZED);
    }
}
