package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class ProductNotOnSaleException extends CustomException {

    public ProductNotOnSaleException() {
        super(ErrorCode.PRODUCT_NOT_ON_SALE);
    }
}
