package com.goods.cart.cart.application.port;

import java.util.UUID;

/**
 * cart가 다른 서비스에 알리는 메시지 목록이다.
 * 토픽과 메시지 형식은 구현체가 정한다.
 */
public interface CartEventPort {

    /** 회원이 장바구니에 상품을 담았음을 알린다. */
    void notifyCartItemAdded(UUID memberId, UUID productId);
}
