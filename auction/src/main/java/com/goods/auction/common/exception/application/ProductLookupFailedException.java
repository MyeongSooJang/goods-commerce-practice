package com.goods.auction.common.exception.application;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class ProductLookupFailedException extends CustomException {

    public ProductLookupFailedException() {
        super(ErrorCode.PRODUCT_LOOKUP_FAILED);
    }
}
