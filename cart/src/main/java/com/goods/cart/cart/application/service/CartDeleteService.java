package com.goods.cart.cart.application.service;

import com.goods.cart.cart.domain.entity.Cart;
import com.goods.cart.cart.domain.repository.CartRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class CartDeleteService {

    private final CartRepository cartRepository;

    /** 고른 장바구니 항목을 지우고, 지운 뒤의 회원 장바구니 전체를 반환한다. */
    public List<Cart> deleteCartItems(UUID memberId, List<UUID> cartIds) {
        cartRepository.deleteAllByMemberIdAndCartIdIn(memberId, cartIds);

        return cartRepository.findAllByMemberId(memberId);
    }

    public void clearCart(UUID memberId) {
        cartRepository.deleteAllByMemberId(memberId);
    }

    public void deleteOrderedItems(UUID memberId, List<UUID> productIds) {
        cartRepository.deleteByMemberIdAndProductIdIn(memberId, productIds);
    }
}
