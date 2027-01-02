package com.goods.auction.domain.model;

import com.goods.auction.common.exception.domain.NotAuctionProductException;
import com.goods.auction.common.exception.domain.NotProductSellerException;
import com.goods.auction.common.exception.domain.ProductAlreadyInAuctionException;
import com.goods.auction.common.exception.domain.ProductNotOnSaleException;
import java.util.UUID;

public record AuctionProduct(
        UUID sellerId,
        boolean auctionType,
        boolean active,
        int stockQuantity
) {

    public void validateAuctionable(UUID requesterId, boolean alreadyInAuction) {
        if (!sellerId.equals(requesterId)) {
            throw new NotProductSellerException();
        }
        if (!auctionType) {
            throw new NotAuctionProductException();
        }
        if (alreadyInAuction) {
            throw new ProductAlreadyInAuctionException();
        }
        if (!active || stockQuantity < 1) {
            throw new ProductNotOnSaleException();
        }
    }
}
