package com.goods.payment.presentation.controller;

import com.goods.payment.application.dto.SellerWithdrawalSummaryResult;
import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.application.service.PaymentSearchService;
import com.goods.payment.application.service.SettlementPayoutService;
import com.goods.payment.presentation.dto.response.ApiResponse;
import com.goods.payment.presentation.dto.response.PaymentSellerWithdrawalSummaryResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/payments")
public class PaymentInternalController {

    private final PaymentSearchService paymentSearchService;
    private final SettlementPayoutService settlementPayoutService;

    public PaymentInternalController(
            PaymentSearchService paymentSearchService,
            SettlementPayoutService settlementPayoutService
    ) {
        this.paymentSearchService = paymentSearchService;
        this.settlementPayoutService = settlementPayoutService;
    }

    @PostMapping("/settlement-payouts")
    public ResponseEntity<ApiResponse<Void>> depositSettlementPayout(@RequestBody SettlementDepositCommand command) {
        settlementPayoutService.deposit(command);
        return ResponseEntity.ok(ApiResponse.success(null));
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
