package com.goods.ai.application.port;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** product 서비스에서 임베딩 대상 상품 전체를 가져온다. 호출 방식(HTTP 페이지 조회 등)은 구현체가 정한다. */
public interface ProductCatalogPort {

    List<ProductSnapshot> findAllProducts();

    record ProductSnapshot(
            UUID productId,
            String title,
            String categoryName,
            String description,
            String status,
            LocalDateTime sourceUpdatedAt
    ) {
    }
}
