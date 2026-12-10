package com.goods.order.presentation.controller;

import com.goods.order.application.dto.DeliveryStatusCountResult;
import com.goods.order.application.service.DeliverySellerService;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.presentation.dto.response.ApiResponse;
import com.goods.order.presentation.dto.response.MemberOrderWithdrawalSummaryResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class OrderInternalController {

    private final OrderSearchService orderSearchService;
    private final DeliverySellerService deliverySellerService;

    @GetMapping("/orders/members/{memberId}/withdrawal-summary")
    public ResponseEntity<ApiResponse<MemberOrderWithdrawalSummaryResponse>> getMemberWithdrawalSummary(
            @PathVariable UUID memberId
    ) {
        boolean hasActiveOrder = orderSearchService.hasActiveOrder(memberId);
        return ResponseEntity.ok(ApiResponse.success(new MemberOrderWithdrawalSummaryResponse(hasActiveOrder)));
    }

    @GetMapping("/deliveries/sellers/{sellerId}/status-counts")
    public ResponseEntity<ApiResponse<DeliveryStatusCountResult>> getSellerDeliveryStatusCounts(
            @PathVariable UUID sellerId
    ) {
        return ResponseEntity.ok(ApiResponse.success(deliverySellerService.getStatusCounts(sellerId)));
    }
}
