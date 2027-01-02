package com.goods.product.application.dto;

import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductOrderStatus;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
/** 상품 한 건의 주문 가능 여부. Controller가 응답 본문으로 그대로 쓴다. */
public class ProductAvailabilityResult {

    private UUID productId;
    private UUID sellerId;
    private String name;
    private BigDecimal price;
    private String thumbnailKeySnapshot;
    private ProductOrderStatus productOrderStatus;

    public static ProductAvailabilityResult notForSale(UUID productId) {
        return new ProductAvailabilityResult(
            productId, null, null, null, null,
            ProductOrderStatus.NOT_FOR_SALE
        );
    }

    public static ProductAvailabilityResult of(
        Product product,
        Integer requestedQuantity,
        String thumbnailKeySnapshot
    ) {
        ProductOrderStatus status = determineOrderStatus(product, requestedQuantity);

        return new ProductAvailabilityResult(
            product.getProductId(),
            product.getSellerId(),
            product.getTitle(),
            product.getPrice(),
            thumbnailKeySnapshot,
            status
        );
    }

    private static ProductOrderStatus determineOrderStatus(Product product, Integer requestedQuantity) {
        if (!product.isDirectlyPurchasable()) {
            return ProductOrderStatus.NOT_FOR_SALE;
        }

        if (product.getStockQuantity() < requestedQuantity) {
            return ProductOrderStatus.INSUFFICIENT_STOCK;
        }

        return ProductOrderStatus.ORDERABLE;
    }
}
