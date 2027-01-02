package com.goods.product.infrastructure.client;

import com.goods.product.domain.model.ProductAuctionStatus;

public record AuctionStatusResponse(
        boolean success,
        ProductAuctionStatus data
) {
}
