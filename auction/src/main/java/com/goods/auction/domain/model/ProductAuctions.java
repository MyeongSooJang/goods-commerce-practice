package com.goods.auction.domain.model;

import com.goods.auction.domain.entity.Auction;
import java.time.LocalDateTime;
import java.util.List;

public class ProductAuctions {

    private final List<Auction> auctions;

    public ProductAuctions(List<Auction> auctions) {
        this.auctions = List.copyOf(auctions);
    }

    public boolean isProductEditableAt(LocalDateTime now) {
        return auctions.stream().noneMatch(auction -> auction.locksProductAt(now));
    }

    public boolean isProductDeletable() {
        return auctions.stream().allMatch(Auction::isClosedWithoutSale);
    }

    public boolean isProductConvertible() {
        return auctions.stream().anyMatch(Auction::isFailed)
                && isProductDeletable();
    }
}
