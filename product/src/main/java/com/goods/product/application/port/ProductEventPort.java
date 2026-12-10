package com.goods.product.application.port;

import com.goods.product.domain.entity.Product;
import java.util.UUID;

/**
 * product가 다른 서비스에 알리는 메시지 목록이다.
 * 토픽, 메시지 형식, outbox에 저장할지 바로 보낼지는 구현체가 정한다.
 * 지금 구현은 모두 호출한 트랜잭션에서 outbox로 저장한다.
 */
public interface ProductEventPort {

    /** 상품이 등록되었음을 알린다. */
    void announceProductCreated(Product product);

    /** 상품 정보가 바뀌었음을 알린다. */
    void announceProductUpdated(Product product);

    /** 상품이 삭제되었음을 알린다. */
    void announceProductDeleted(Product product);

    /** 상품 썸네일이 바뀌었음을 알린다. 남은 이미지가 없으면 thumbnailKey는 빈 문자열이다. */
    void announceThumbnailChanged(UUID productId, String thumbnailKey);
}
