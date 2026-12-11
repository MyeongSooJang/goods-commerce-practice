package com.goods.payment.presentation.controller;

import com.goods.payment.application.dto.SellerWithdrawalSummaryResult;
import com.goods.payment.application.service.PaymentSearchService;
import com.goods.payment.presentation.dto.response.ApiResponse;
import com.goods.payment.presentation.dto.response.PaymentSellerWithdrawalSummaryResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/payments")
public class PaymentInternalController {

    private final PaymentSearchService paymentSearchService;

    public PaymentInternalController(PaymentSearchService paymentSearchService) {
        this.paymentSearchService = paymentSearchService;
    }

    @GetMapping("/sellers/{sellerId}/withdrawal-summary")
    public ResponseEntity<ApiResponse<PaymentSellerWithdrawalSummaryResponse>> getSellerWithdrawalSummary(
            @PathVariable UUID sellerId
    ) {
        SellerWithdrawalSummaryResult summary = paymentSearchService.findSellerWithdrawalSummary(sellerId);

        return ResponseEntity.ok(ApiResponse.success(
                new PaymentSellerWithdrawalSummaryResponse(
                        summary.hasPendingIncome(),
                        summary.hasPendingWithdrawRequest()
                )
        ));
    }
}
