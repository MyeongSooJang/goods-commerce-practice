package com.goods.product.infrastructure.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "auction-service", url = "${services.auction.url}", path = "/internal/auctions")
public interface AuctionClient {

    @GetMapping("/products/{productId}/status")
    AuctionStatusResponse findAuctionStatus(@PathVariable("productId") UUID productId);
}
