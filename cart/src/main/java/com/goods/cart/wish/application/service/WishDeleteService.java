package com.goods.cart.wish.application.service;

import com.goods.cart.cart.application.service.CartUpdateService;
import com.goods.cart.wish.domain.entity.Wish;
import com.goods.cart.wish.domain.repository.WishRepository;
import com.goods.cart.wish.common.exception.WishNotFoundException;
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

        cartUpdateService.addCartItem(memberId, wish.getProductId(), 1);

        wishRepository.delete(wish);
    }
}
