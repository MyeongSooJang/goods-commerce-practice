package com.goods.auction.presentation.controller;

import com.goods.auction.application.dto.AuctionSellerBlockingResult;
import com.goods.auction.application.dto.ProductAuctionStatusResult;
import com.goods.auction.application.service.AuctionSearchService;
import com.goods.auction.presentation.dto.response.ApiResponse;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/auctions")
@RequiredArgsConstructor
public class AuctionInternalController {

    private final AuctionSearchService auctionSearchService;

    @GetMapping("/sellers/{sellerId}/blocking-summary")
    public ResponseEntity<ApiResponse<AuctionSellerBlockingResult>> getSellerBlockingSummary(
            @PathVariable UUID sellerId
    ) {
        return ResponseEntity.ok(ApiResponse.success(auctionSearchService.findSellerBlocking(sellerId)));
    }

    @GetMapping("/products/{productId}/status")
    public ResponseEntity<ApiResponse<ProductAuctionStatusResult>> getProductStatus(@PathVariable UUID productId) {
        return ResponseEntity.ok(ApiResponse.success(
                auctionSearchService.findProductStatus(productId, LocalDateTime.now())));
    }
}
