package com.goods.cart.wish.application.service;

import com.goods.cart.wish.domain.entity.Wish;
import com.goods.cart.wish.domain.repository.WishRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class WishCreateService {

    private final WishRepository wishRepository;

    /** 찜이 있으면 지우고 없으면 만든다. 찜이 새로 추가됐으면 true를 반환한다. */
    public boolean toggleWish(UUID memberId, UUID productId) {
        if (wishRepository.existsByMemberIdAndProductId(memberId, productId)) {
            wishRepository.deleteByMemberIdAndProductId(memberId, productId);
            return false;
        }

        Wish wish = Wish.create(memberId, productId);
        wishRepository.save(wish);

        return true;
    }
}
