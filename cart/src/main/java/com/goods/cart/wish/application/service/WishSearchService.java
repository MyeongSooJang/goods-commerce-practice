package com.goods.cart.wish.application.service;

import com.goods.cart.wish.domain.entity.Wish;
import com.goods.cart.wish.domain.repository.WishRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class WishSearchService {

    private final WishRepository wishRepository;

    public List<Wish> findWishes(UUID memberId) {
        return wishRepository.findByMemberId(memberId);
    }
}
