package com.goods.order.application.port.dto.response;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.model.OrderProduct;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductInfoTest {

    @Test
    void 가격이_없는_구매_불가_상품은_주문할_수_없는_상품으로_거절한다() {
        // given
        ProductInfo productInfo = new ProductInfo(
                UUID.randomUUID(), null, null, null, null, ProductOrderStatus.NOT_FOR_SALE);

        // when
        OrderProduct product = productInfo.createOrderProduct(1);

        // then
        assertThatThrownBy(product::validateOrderable)
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PRODUCT_NOT_ORDERABLE);
    }
}
