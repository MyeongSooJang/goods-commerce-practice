package com.goods.cart.wish.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.cart.wish.application.service.WishCreateService;
import com.goods.cart.wish.application.service.WishDeleteService;
import com.goods.cart.wish.application.service.WishSearchService;
import com.goods.cart.wish.domain.entity.Wish;
import com.goods.cart.wish.presentation.dto.response.WishListResponse;
import com.goods.cart.wish.presentation.dto.response.WishToggleResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wishes")
@RequiredArgsConstructor
@Validated
public class WishController {

    private final WishCreateService wishCreateService;
    private final WishSearchService wishSearchService;
    private final WishDeleteService wishDeleteService;

    @GetMapping
    public ResponseEntity<WishListResponse> findWishes(
        @CurrentMember AuthenticatedMember authenticatedMember
    ) {
        List<Wish> wishes = wishSearchService.findWishes(authenticatedMember.memberId());
        List<UUID> productIds = wishes.stream()
            .map(Wish::getProductId)
            .toList();
        return ResponseEntity.ok(new WishListResponse(productIds, productIds.size()));
    }

    @PostMapping("/{productId}")
    public ResponseEntity<WishToggleResponse> toggleWish(
        @CurrentMember AuthenticatedMember authenticatedMember,
        @PathVariable UUID productId
    ) {
        boolean added = wishCreateService.toggleWish(authenticatedMember.memberId(), productId);
        return ResponseEntity.ok(new WishToggleResponse(added));
    }

    @PostMapping("/{wishId}/to-cart")
    public ResponseEntity<Void> moveWishToCart(
        @CurrentMember AuthenticatedMember authenticatedMember,
        @PathVariable UUID wishId
    ) {
        wishDeleteService.moveToCart(authenticatedMember.memberId(), wishId);
        return ResponseEntity.noContent().build();
    }
}
