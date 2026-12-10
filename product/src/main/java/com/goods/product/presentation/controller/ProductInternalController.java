package com.goods.product.presentation.controller;

import com.goods.product.application.service.ProductSearchService;
import com.goods.product.presentation.dto.response.ProductSellerWithdrawalSummaryResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/products")
@RequiredArgsConstructor
public class ProductInternalController {

    private final ProductSearchService productSearchService;

    @GetMapping("/sellers/{sellerId}/withdrawal-summary")
    public ResponseEntity<ProductSellerWithdrawalSummaryResponse> getSellerWithdrawalSummary(
            @PathVariable UUID sellerId
    ) {
        return ResponseEntity.ok(
                new ProductSellerWithdrawalSummaryResponse(
                        productSearchService.hasActiveProductsBySellerId(sellerId.toString())
                )
        );
    }
}
