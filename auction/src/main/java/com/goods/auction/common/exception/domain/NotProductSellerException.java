package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class NotProductSellerException extends CustomException {

    public NotProductSellerException() {
        super(ErrorCode.NOT_PRODUCT_SELLER);
    }
}
