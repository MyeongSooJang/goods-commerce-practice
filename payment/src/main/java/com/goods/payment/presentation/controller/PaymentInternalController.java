package com.goods.payment.presentation.controller;

import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.dto.PaymentRefundCommand;
import com.goods.payment.application.dto.PaymentRefundItemCommand;
import com.goods.payment.application.dto.SellerPendingFundsResult;
import com.goods.payment.application.dto.SellerRefundCommand;
import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.application.service.OrderPaymentService;
import com.goods.payment.application.service.PaymentRefundService;
import com.goods.payment.application.service.PaymentSearchService;
import com.goods.payment.application.service.SettlementPayoutService;
import com.goods.payment.presentation.dto.request.PaymentCancellationRequest;
import com.goods.payment.presentation.dto.request.SellerRefundConfirmRequest;
import com.goods.payment.presentation.dto.response.ApiResponse;
import com.goods.payment.presentation.dto.response.PaymentRefundResponse;
import com.goods.payment.presentation.dto.response.PaymentSellerWithdrawalSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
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
    private final OrderPaymentService orderPaymentService;
    private final PaymentRefundService paymentRefundService;

    public PaymentInternalController(
            PaymentSearchService paymentSearchService,
            SettlementPayoutService settlementPayoutService,
            OrderPaymentService orderPaymentService,
            PaymentRefundService paymentRefundService
    ) {
        this.paymentSearchService = paymentSearchService;
        this.settlementPayoutService = settlementPayoutService;
        this.orderPaymentService = orderPaymentService;
        this.paymentRefundService = paymentRefundService;
    }

    @PostMapping("/orders")
    @Operation(summary = "주문 결제")
    public ResponseEntity<ApiResponse<OrderPaymentApiResult>> payOrder(
            @Valid @RequestBody OrderPaymentApiCommand request
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderPaymentService.payOrder(request)));
    }

    @PostMapping("/cancellations")
    @Operation(summary = "주문 취소 요청")
    public ResponseEntity<ApiResponse<PaymentRefundResponse>> requestOrderCancellation(
            @Valid @RequestBody PaymentCancellationRequest request
    ) {
        PaymentRefundCommand command = new PaymentRefundCommand(
                request.orderId(),
                request.buyerMemberId(),
                request.orderCancelRequestId(),
                request.refundType(),
                request.reason(),
                request.items().stream()
                       .map(item -> new PaymentRefundItemCommand(item.orderItemId(), item.refundAmount()))
                       .toList(),
                request.auctionId(),
                request.auctionDepositHandling()
        );
        PaymentRefundResponse response = PaymentRefundResponse.from(
                paymentRefundService.requestCancellation(command));
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/seller/refunds/confirm")
    @Operation(summary = "판매자 반품 수령 확인 후 환불")
    public ResponseEntity<ApiResponse<PaymentRefundResponse>> requestSellerRefundConfirm(
            @Valid @RequestBody SellerRefundConfirmRequest request
    ) {
        SellerRefundCommand command = new SellerRefundCommand(
                request.orderId(),
                request.sellerMemberId(),
                request.orderCancelRequestId(),
                request.refundType(),
                request.reason(),
                request.items().stream()
                       .map(item -> item.orderItemId())
                       .toList(),
                request.auctionId(),
                request.auctionDepositHandling()
        );
        PaymentRefundResponse response = PaymentRefundResponse.from(paymentRefundService.requestSellerRefund(command));
        return ResponseEntity.ok(ApiResponse.success(response));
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
        SellerPendingFundsResult summary = paymentSearchService.findSellerPendingFunds(sellerId);

        return ResponseEntity.ok(ApiResponse.success(
                new PaymentSellerWithdrawalSummaryResponse(
                        summary.hasPendingIncome(),
                        summary.hasPendingWithdrawRequest()
                )
        ));
    }
}
