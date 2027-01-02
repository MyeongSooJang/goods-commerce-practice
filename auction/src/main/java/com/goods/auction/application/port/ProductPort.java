package com.goods.auction.application.port;

import com.goods.auction.domain.model.AuctionProduct;
import java.util.UUID;

public interface ProductPort {

    AuctionProduct findProduct(UUID productId);
}
