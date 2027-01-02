package com.goods.product.application.service;

import com.goods.product.application.port.AuctionPort;
import com.goods.product.domain.entity.Product;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProductEditGuard {

    private final AuctionPort auctionPort;

    public void validateEditable(Product product) {
        if (!product.isAuction()) {
            return;
        }
        auctionPort.findAuctionStatus(product.getProductId()).validateEditable();
    }

    public void validateDeletable(Product product) {
        if (!product.isAuction()) {
            return;
        }
        auctionPort.findAuctionStatus(product.getProductId()).validateDeletable();
    }
}
