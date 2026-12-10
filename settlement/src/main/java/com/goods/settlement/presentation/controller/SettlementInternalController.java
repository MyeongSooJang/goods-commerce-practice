package com.goods.settlement.presentation.controller;

import com.goods.settlement.application.dto.PagedResult;
import com.goods.settlement.application.dto.PartialSettlementAvailableItemResult;
import com.goods.settlement.application.dto.SellerSettlementListItemResult;
import com.goods.settlement.application.service.PartialSettlementAvailabilityService;
import com.goods.settlement.application.service.SellerSettlementSearchService;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.presentation.dto.response.ApiResponse;
import com.goods.settlement.presentation.dto.response.SettlementSellerWithdrawalSummaryResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/settlements")
public class SettlementInternalController {

    private final SellerSettlementSearchService sellerSettlementSearchService;
    private final PartialSettlementAvailabilityService partialSettlementAvailabilityService;

    public SettlementInternalController(
            SellerSettlementSearchService sellerSettlementSearchService,
            PartialSettlementAvailabilityService partialSettlementAvailabilityService
    ) {
        this.sellerSettlementSearchService = sellerSettlementSearchService;
        this.partialSettlementAvailabilityService = partialSettlementAvailabilityService;
    }

    @GetMapping("/sellers/{sellerId}/withdrawal-summary")
    public ResponseEntity<ApiResponse<SettlementSellerWithdrawalSummaryResponse>> getSellerWithdrawalSummary(
            @PathVariable UUID sellerId
    ) {
        PagedResult<SellerSettlementListItemResult> pendingSettlements = sellerSettlementSearchService.findSettlements(
                sellerId,
                null,
                SettlementStatus.PENDING,
                null,
                null,
                0,
                1
        );
        PagedResult<SellerSettlementListItemResult> processingSettlements = sellerSettlementSearchService.findSettlements(
                sellerId,
                null,
                SettlementStatus.PROCESSING,
                null,
                null,
                0,
                1
        );
        List<PartialSettlementAvailableItemResult> partialAvailables =
                partialSettlementAvailabilityService.findAvailableItemsForPartialSettlement(sellerId);

        return ResponseEntity.ok(ApiResponse.success(
                new SettlementSellerWithdrawalSummaryResponse(
                        pendingSettlements.totalElements() > 0,
                        processingSettlements.totalElements() > 0,
                        !partialAvailables.isEmpty()
                )
        ));
    }
}
