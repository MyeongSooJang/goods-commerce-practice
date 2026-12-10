package com.goods.cart.wish.application.service;

import com.goods.cart.cart.application.service.CartUpdateService;
import com.goods.cart.cart.presentation.dto.request.AddCartItemRequest;
import com.goods.cart.wish.domain.entity.Wish;
import com.goods.cart.wish.domain.repository.WishRepository;
import com.goods.cart.wish.presentation.exception.WishNotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class WishDeleteService {

    private final WishRepository wishRepository;
    private final CartUpdateService cartUpdateService;

    public void moveToCart(UUID memberId, UUID wishId) {
        Wish wish = wishRepository.findById(wishId)
                .orElseThrow(WishNotFoundException::new);

        wish.validateWishOwner(memberId);

        AddCartItemRequest request = new AddCartItemRequest(wish.getProductId(), 1);
        cartUpdateService.addCartItem(memberId, request);

        wishRepository.delete(wish);
    }
}
