package com.goods.order.domain.enumtype;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;

public enum ProductOrderStatus {
    ORDERABLE,      // 구매 가능
    INSUFFICIENT_STOCK,   // 재고 부족
    NOT_FOR_SALE;    // 판매 불가 상품

    public void validateOrderable() {
        if (this == INSUFFICIENT_STOCK) {
            throw new CustomException(ErrorCode.INSUFFICIENT_STOCK);
        }
        if (this == NOT_FOR_SALE) {
            throw new CustomException(ErrorCode.PRODUCT_NOT_ORDERABLE);
        }
    }
}
