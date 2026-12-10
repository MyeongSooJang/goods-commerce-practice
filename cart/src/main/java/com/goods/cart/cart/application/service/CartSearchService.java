package com.goods.cart.cart.application.service;

import com.goods.cart.cart.domain.entity.Cart;
import com.goods.cart.cart.domain.repository.CartRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CartSearchService {

    private final CartRepository cartRepository;

    public List<Cart> findCart(UUID memberId) {
        return cartRepository.findAllByMemberId(memberId);
    }
}
