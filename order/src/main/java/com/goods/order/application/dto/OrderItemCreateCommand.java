package com.goods.order.application.dto;

import com.goods.order.application.port.dto.request.ProductStockDeductRequest;
import com.goods.order.application.port.dto.response.ProductInfo;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.model.OrderProduct;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record OrderItemCreateCommand(

        @NotNull(message = "상품 ID는 필수입니다.")
        UUID productId,

        @NotNull(message = "수량은 1개 이상이어야 합니다.")
        @Min(1)
        Integer quantity
) {

    public ProductStockDeductRequest createStockDeductRequest() {
        return new ProductStockDeductRequest(productId, quantity);
    }

    public OrderProduct createOrderProduct(List<ProductInfo> products) {
        return products.stream()
                .filter(product -> product.productId().equals(productId))
                .findFirst()
                .map(product -> product.createOrderProduct(quantity))
                .orElseThrow(() -> new CustomException(ErrorCode.PRODUCT_NOT_FOUND));
    }
}
