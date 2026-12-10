package com.goods.cart.cart.application.service;

import com.goods.cart.cart.domain.entity.Cart;
import com.goods.cart.cart.domain.repository.CartRepository;
import com.goods.cart.cart.presentation.dto.response.CartItemResponse;
import com.goods.cart.cart.presentation.dto.response.CartResponse;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CartSearchService {

    private final CartRepository cartRepository;

    public CartResponse findCart(UUID memberId) {
        List<Cart> cartItems = cartRepository.findAllByMemberId(memberId);

        List<CartItemResponse> itemResponses = cartItems.stream()
            .map(CartItemResponse::from)
            .collect(Collectors.toList());

        return CartResponse.of(memberId, itemResponses);
    }
}
