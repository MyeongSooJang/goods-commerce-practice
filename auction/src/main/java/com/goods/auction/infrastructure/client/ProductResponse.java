package com.goods.auction.infrastructure.client;

import com.goods.auction.domain.model.AuctionProduct;
import java.util.UUID;

public record ProductResponse(
        UUID productId,
        UUID sellerId,
        String type,
        String status,
        int count
) {

    public AuctionProduct toAuctionProduct() {
        return new AuctionProduct(sellerId,
                                  "AUCTION".equals(type),
                                  "ACTIVE".equals(status),
                                  count);
    }
}
