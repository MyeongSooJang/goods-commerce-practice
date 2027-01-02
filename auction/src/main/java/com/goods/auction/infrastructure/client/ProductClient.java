package com.goods.auction.infrastructure.client;

import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "product-service", url = "${services.product.url}", path = "/api/products")
public interface ProductClient {

    @GetMapping("/by-ids")
    List<ProductResponse> findProductsByIds(@RequestParam("productIds") List<UUID> productIds);
}
