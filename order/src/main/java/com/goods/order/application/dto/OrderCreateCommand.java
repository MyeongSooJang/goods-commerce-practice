package com.goods.order.application.dto;

import com.goods.order.application.port.dto.request.ProductStockDeductRequest;
import com.goods.order.application.port.dto.response.ProductInfo;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.model.OrderProduct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** 일반 주문 생성 입력. Controller가 요청 본문으로 그대로 받는다. */
public record OrderCreateCommand(

        @NotBlank(message = "주소를 입력해주세요.")
        String address,

        @NotBlank(message = "상세 주소를 입력해주세요.")
        String addressDetail,

        @NotBlank(message = "우편 번호를 입력해주세요.")
        String zipCode,

        @NotBlank(message = "받는 사람을 입력해주세요")
        String receiver,

        @NotBlank(message = "받는 사람의 휴대폰 번호를 입력해주세요")
        String receiverPhone,

        @NotEmpty(message = "주문 상품은 최소 1개 이상이어야 합니다.")
        @Valid
        List<OrderItemCreateCommand> orderItemRequest
) {

    public List<ProductStockDeductRequest> createStockDeductRequests() {
        validateNotEmpty();
        validateNoDuplicateProduct();
        return orderItemRequest.stream()
                .map(OrderItemCreateCommand::createStockDeductRequest)
                .toList();
    }

    public List<OrderProduct> createOrderProducts(List<ProductInfo> products) {
        return orderItemRequest.stream()
                .map(item -> item.createOrderProduct(products))
                .toList();
    }

    private void validateNotEmpty() {
        if (orderItemRequest.isEmpty()) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    private void validateNoDuplicateProduct() {
        long productCount = orderItemRequest.stream()
                .map(OrderItemCreateCommand::productId)
                .distinct()
                .count();
        if (productCount != orderItemRequest.size()) {
            throw new CustomException(ErrorCode.DUPLICATE_PRODUCT_REQUEST);
        }
    }
}
