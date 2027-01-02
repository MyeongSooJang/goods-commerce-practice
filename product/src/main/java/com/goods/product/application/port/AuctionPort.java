package com.goods.product.application.port;

import com.goods.product.domain.model.ProductAuctionStatus;
import java.util.UUID;

public interface AuctionPort {

    ProductAuctionStatus findAuctionStatus(UUID productId);
}
