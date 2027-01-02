package com.goods.product.common.exception;

public class ProductNotConvertibleException extends CustomException {
    public ProductNotConvertibleException() {
        super(ErrorCode.PRODUCT_NOT_CONVERTIBLE);
    }
}
