package com.goods.auction.infrastructure.client;

import com.goods.auction.application.port.ProductPort;
import com.goods.auction.common.exception.application.ProductLookupFailedException;
import com.goods.auction.common.exception.application.ProductNotFoundException;
import com.goods.auction.domain.model.AuctionProduct;
import feign.FeignException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProductClientAdapter implements ProductPort {

    private final ProductClient productClient;

    @Override
    public AuctionProduct findProduct(UUID productId) {
        return requestProducts(productId).stream()
                .findFirst()
                .map(ProductResponse::toAuctionProduct)
                .orElseThrow(ProductNotFoundException::new);
    }

    private List<ProductResponse> requestProducts(UUID productId) {
        try {
            return productClient.findProductsByIds(List.of(productId));
        } catch (FeignException e) {
            log.error("상품 조회에 실패했습니다. productId={}, status={}", productId, e.status(), e);
            throw new ProductLookupFailedException();
        }
    }
}
