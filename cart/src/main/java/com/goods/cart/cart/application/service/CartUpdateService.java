package com.goods.cart.cart.application.service;

import com.goods.cart.cart.application.port.CartEventPort;
import com.goods.cart.cart.common.exception.CartItemDuplicateException;
import com.goods.cart.cart.common.exception.CartItemNotFoundException;
import com.goods.cart.cart.common.exception.CartLimitExceededException;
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
public class CartUpdateService {

    private static final int MAX_CART_ITEMS = 10;

    private final CartRepository cartRepository;
    private final CartEventPort cartEventPort;

    /** 상품을 장바구니에 담고, 담은 뒤의 회원 장바구니 전체를 반환한다. */
    public List<Cart> addCartItem(UUID memberId, UUID productId, Integer quantity) {
        validateDuplicateItem(memberId, productId);
        validateCartItemRange(memberId);

        Cart cart = Cart.create(memberId, productId, quantity);
        cartRepository.save(cart);

        cartEventPort.notifyCartItemAdded(memberId, productId);

        return cartRepository.findAllByMemberId(memberId);
    }

    private void validateCartItemRange(UUID memberId) {
        if (cartRepository.countCartItems(memberId) >= MAX_CART_ITEMS) {
            throw new CartLimitExceededException();
        }
    }

    private void validateDuplicateItem(UUID memberId, UUID productId) {
        if (cartRepository.existsByMemberIdAndProductId(memberId, productId)) {
            throw new CartItemDuplicateException();
        }
    }

    /** 장바구니 항목 수량을 바꾸고, 바꾼 뒤의 회원 장바구니 전체를 반환한다. */
    public List<Cart> updateCartItem(UUID memberId, UUID cartId, Integer quantity) {
        Cart cart = findCart(cartId);
        cart.validateOwner(memberId);
        cart.updateQuantity(quantity);
        cartRepository.save(cart);

        return cartRepository.findAllByMemberId(memberId);
    }

    private Cart findCart(UUID cartId) {
        return cartRepository.findById(cartId)
            .orElseThrow(CartItemNotFoundException::new);
    }
}
