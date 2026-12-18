package com.goods.settlement.presentation.controller;

import com.goods.settlement.application.service.SellerWithdrawalSummaryService;
import com.goods.settlement.presentation.dto.response.ApiResponse;
import com.goods.settlement.presentation.dto.response.SettlementSellerWithdrawalSummaryResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/settlements")
@RequiredArgsConstructor
public class SettlementInternalController {

    private final SellerWithdrawalSummaryService sellerWithdrawalSummaryService;

    @GetMapping("/sellers/{sellerId}/withdrawal-summary")
    public ResponseEntity<ApiResponse<SettlementSellerWithdrawalSummaryResponse>> getSellerWithdrawalSummary(
            @PathVariable UUID sellerId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                new SettlementSellerWithdrawalSummaryResponse(sellerWithdrawalSummaryService.summarize(sellerId))
        ));
    }
}
