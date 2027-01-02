package com.goods.product.domain.model;

import com.goods.product.common.exception.ProductHasScheduledAuctionException;
import com.goods.product.common.exception.ProductLockedByAuctionException;
import com.goods.product.common.exception.ProductNotConvertibleException;

public record ProductAuctionStatus(
        boolean editable,
        boolean deletable,
        boolean convertible
) {

    public void validateEditable() {
        if (!editable) {
            throw new ProductLockedByAuctionException();
        }
    }

    public void validateDeletable() {
        validateEditable();
        if (!deletable) {
            throw new ProductHasScheduledAuctionException();
        }
    }

    public void validateConvertible() {
        if (!convertible) {
            throw new ProductNotConvertibleException();
        }
    }
}
