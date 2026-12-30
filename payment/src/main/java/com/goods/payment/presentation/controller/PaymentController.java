package com.goods.payment.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.payment.application.dto.CardPaymentConfirmCommand;
import com.goods.payment.application.dto.ChargeConfirmCommand;
import com.goods.payment.application.dto.ChargeConfirmFailureCommand;
import com.goods.payment.application.dto.ChargeCreateCommand;
import com.goods.payment.application.dto.WithdrawCommand;
import com.goods.payment.application.service.CardPaymentConfirmService;
import com.goods.payment.application.service.ConfirmChargeFailureService;
import com.goods.payment.application.service.ConfirmChargeService;
import com.goods.payment.application.service.CreateChargeService;
import com.goods.payment.application.service.PaymentSearchService;
import com.goods.payment.application.service.WithdrawService;
import com.goods.payment.presentation.dto.request.CardPaymentConfirmRequest;
import com.goods.payment.presentation.dto.request.ChargeConfirmFailureRequest;
import com.goods.payment.presentation.dto.request.ChargeConfirmRequest;
import com.goods.payment.presentation.dto.request.ChargeCreateRequest;
import com.goods.payment.presentation.dto.response.ApiResponse;
import com.goods.payment.presentation.dto.response.CardPaymentConfirmResponse;
import com.goods.payment.presentation.dto.response.ChargeConfirmFailureResponse;
import com.goods.payment.presentation.dto.response.ChargeConfirmResponse;
import com.goods.payment.presentation.dto.response.ChargeCreateResponse;
import com.goods.payment.presentation.dto.response.ChargeDetailResponse;
import com.goods.payment.presentation.dto.response.ChargeListItemResponse;
import com.goods.payment.presentation.dto.response.EscrowTransactionItemResponse;
import com.goods.payment.presentation.dto.response.OrderPaymentDetailResponse;
import com.goods.payment.presentation.dto.response.PagedResponse;
import com.goods.payment.presentation.dto.response.PendingSellerIncomeItemResponse;
import com.goods.payment.presentation.dto.response.WalletSummaryResponse;
import com.goods.payment.presentation.dto.response.WalletTransactionItemResponse;
import com.goods.payment.presentation.dto.response.WithdrawRequestResponse;
import com.goods.payment.presentation.dto.response.WithdrawResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payment", description = "충전/지갑/환불 API")
public class PaymentController {

    private final CreateChargeService createChargeService;
    private final ConfirmChargeService confirmChargeService;
    private final CardPaymentConfirmService cardPaymentConfirmService;
    private final ConfirmChargeFailureService confirmChargeFailureService;
    private final PaymentSearchService paymentSearchService;
    private final WithdrawService withdrawService;

    public PaymentController(
            CreateChargeService createChargeService,
            ConfirmChargeService confirmChargeService,
            CardPaymentConfirmService cardPaymentConfirmService,
            ConfirmChargeFailureService confirmChargeFailureService,
            PaymentSearchService paymentSearchService,
            WithdrawService withdrawService
    ) {
        this.createChargeService = createChargeService;
        this.confirmChargeService = confirmChargeService;
        this.cardPaymentConfirmService = cardPaymentConfirmService;
        this.confirmChargeFailureService = confirmChargeFailureService;
        this.paymentSearchService = paymentSearchService;
        this.withdrawService = withdrawService;
    }

    @GetMapping("/wallet")
    @Operation(summary = "내 예치금 금액 조회")
    public ResponseEntity<ApiResponse<WalletSummaryResponse>> findWalletSummary(
            @CurrentMember AuthenticatedMember authenticatedMember
    ) {
        WalletSummaryResponse response = WalletSummaryResponse.from(
                paymentSearchService.findWallet(authenticatedMember.memberId())
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/charges")
    @Operation(summary = "내 충전 목록 조회")
    public ResponseEntity<ApiResponse<PagedResponse<ChargeListItemResponse>>> findAllCharges(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var result = paymentSearchService.findAllCharges(authenticatedMember.memberId(), page, size);
        List<ChargeListItemResponse> items = result.items()
                                                   .stream()
                                                   .map(ChargeListItemResponse::from)
                                                   .toList();
        PagedResponse<ChargeListItemResponse> response = new PagedResponse<>(
                items,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages(),
                result.hasNext()
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/charges/{chargeId}")
    @Operation(summary = "충전 상세 조회")
    public ResponseEntity<ApiResponse<ChargeDetailResponse>> findChargeDetail(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID chargeId
    ) {
        ChargeDetailResponse response = ChargeDetailResponse.from(
                paymentSearchService.findCharge(authenticatedMember.memberId(), chargeId)
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/transactions")
    @Operation(summary = "지갑 거래내역 조회")
    public ResponseEntity<ApiResponse<PagedResponse<WalletTransactionItemResponse>>> findAllTransactions(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var result = paymentSearchService.findAllWalletTransactions(authenticatedMember.memberId(), page, size);
        List<WalletTransactionItemResponse> items = result.items().stream()
                                                          .map(WalletTransactionItemResponse::from)
                                                          .toList();
        PagedResponse<WalletTransactionItemResponse> response = new PagedResponse<>(
                items,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages(),
                result.hasNext()
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/seller/pending-incomes")
    @Operation(summary = "판매자 지급 대기 내역 조회")
    public ResponseEntity<ApiResponse<PagedResponse<PendingSellerIncomeItemResponse>>> findAllPendingSellerIncomes(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var result = paymentSearchService.findAllPendingSellerIncomes(authenticatedMember.memberId(), page, size);
        List<PendingSellerIncomeItemResponse> items = result.items().stream()
                                                            .map(PendingSellerIncomeItemResponse::from)
                                                            .toList();
        PagedResponse<PendingSellerIncomeItemResponse> response = new PagedResponse<>(
                items,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages(),
                result.hasNext()
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/withdrawals")
    @Operation(summary = "예치금 출금 내역 조회")
    public ResponseEntity<ApiResponse<PagedResponse<WithdrawRequestResponse>>> findAllWithdrawRequests(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var result = paymentSearchService.findAllWithdrawRequests(authenticatedMember.memberId(), page, size);
        List<WithdrawRequestResponse> items = result.items().stream()
                                                     .map(WithdrawRequestResponse::from)
                                                     .toList();
        PagedResponse<WithdrawRequestResponse> response = new PagedResponse<>(
                items,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages(),
                result.hasNext()
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/seller/orders/{orderId}/escrow-transactions")
    @Operation(summary = "판매자 주문 escrow transaction 이력 조회")
    public ResponseEntity<ApiResponse<List<EscrowTransactionItemResponse>>> findSellerOrderEscrowTransactions(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId
    ) {
        if (authenticatedMember.role() != MemberRole.SELLER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "판매자 권한이 필요합니다.");
        }

        List<EscrowTransactionItemResponse> response = paymentSearchService.findAllEscrowTransactions(
                                                                                   authenticatedMember.memberId(),
                                                                                   orderId
                                                                           ).stream()
                                                                           .map(EscrowTransactionItemResponse::from)
                                                                           .toList();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/charge")
    @Operation(summary = "충전 요청 생성")
    public ResponseEntity<ApiResponse<ChargeCreateResponse>> createCharge(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody ChargeCreateRequest request
    ) {
        ChargeCreateCommand command = new ChargeCreateCommand(
                authenticatedMember.memberId(),
                request.amount()
        );
        // response 형 변환이 컨트롤러에서 이루어지는 것은 아쉽지만 클린아키텍처상 application 결과를 외부 응답 형식으로
        // 바꾸는 것은 외부 계층의 책임이는 ai의 판단이 적절하다고 생각함.
        ChargeCreateResponse response = ChargeCreateResponse.from(createChargeService.createCharge(command));
        // 코딩 컨벤션에서 정한 공통 응답으로 반환
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PostMapping("/charge/fail")
    @Operation(summary = "충전 실패 반영")
    public ResponseEntity<ApiResponse<ChargeConfirmFailureResponse>> confirmChargeFailure(
            @Valid @RequestBody ChargeConfirmFailureRequest request
    ) {
        ChargeConfirmFailureCommand command = new ChargeConfirmFailureCommand(
                request.orderId(),
                request.code(),
                request.message()
        );
        ChargeConfirmFailureResponse response = ChargeConfirmFailureResponse.from(
                confirmChargeFailureService.confirmChargeFailure(command)
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/confirm")
    @Operation(summary = "충전 승인 확정")
    public ResponseEntity<ApiResponse<ChargeConfirmResponse>> confirmCharge(
            @Valid @RequestBody ChargeConfirmRequest request
    ) {
        ChargeConfirmCommand command = new ChargeConfirmCommand(
                request.chargeId(),
                request.paymentKey(),
                request.orderId(),
                request.amount()
        );
        ChargeConfirmResponse response = ChargeConfirmResponse.from(confirmChargeService.confirmCharge(command));
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/card/confirm")
    @Operation(summary = "카드 결제 승인 확정")
    public ResponseEntity<ApiResponse<CardPaymentConfirmResponse>> confirmCardPayment(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody CardPaymentConfirmRequest request
    ) {
        CardPaymentConfirmCommand command = new CardPaymentConfirmCommand(
                authenticatedMember.memberId(),
                request.orderId(),
                request.paymentKey(),
                request.amount()
        );
        CardPaymentConfirmResponse response = CardPaymentConfirmResponse.from(
                cardPaymentConfirmService.confirmCardPayment(command)
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/orders/{orderId}")
    @Operation(summary = "주문 결제 정보 조회")
    public ResponseEntity<ApiResponse<OrderPaymentDetailResponse>> findOrderPayment(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId
    ) {
        OrderPaymentDetailResponse response = OrderPaymentDetailResponse.from(
                paymentSearchService.findOrderPayment(authenticatedMember.memberId(), orderId)
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/withdrawals")
    @Operation(summary = "예치금 출금 요청")
    public ResponseEntity<ApiResponse<WithdrawResponse>> withdraw(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody WithdrawCommand command
    ) {
        WithdrawResponse response = WithdrawResponse.from(
                withdrawService.withdraw(authenticatedMember.memberId(), command)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }
}
