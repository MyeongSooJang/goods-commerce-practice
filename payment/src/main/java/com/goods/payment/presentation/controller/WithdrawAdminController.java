package com.goods.payment.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.common.security.auth.util.RoleGuard;
import com.goods.payment.application.service.WithdrawService;
import com.goods.payment.presentation.dto.request.WithdrawFailRequest;
import com.goods.payment.presentation.dto.response.ApiResponse;
import com.goods.payment.presentation.dto.response.WithdrawAccountResponse;
import com.goods.payment.presentation.dto.response.WithdrawListItemResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/admin/payments/withdrawals")
@Tag(name = "Withdraw Admin", description = "관리자 출금 송금 처리 API")
public class WithdrawAdminController {

    private final WithdrawService withdrawService;

    public WithdrawAdminController(WithdrawService withdrawService) {
        this.withdrawService = withdrawService;
    }

    @GetMapping("/{withdrawRequestId}/account")
    @Operation(summary = "출금 송금 계좌 조회", description = "처리 중(PROCESSING) 출금 요청의 송금 계좌를 복호화해 보여 준다.")
    public ResponseEntity<ApiResponse<WithdrawAccountResponse>> findTransferAccount(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID withdrawRequestId
    ) {
        RoleGuard.requireRole(authenticatedMember, MemberRole.ADMIN);
        WithdrawAccountResponse response = new WithdrawAccountResponse(
                withdrawService.findTransferAccount(withdrawRequestId)
        );
        log.info("출금 계좌 조회: adminId={}, withdrawRequestId={}", authenticatedMember.memberId(), withdrawRequestId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(response));
    }

    @PostMapping("/{withdrawRequestId}/complete")
    @Operation(summary = "출금 송금 완료 처리", description = "송금을 마친 처리 중(PROCESSING) 출금 요청을 완료(COMPLETED)로 바꾼다.")
    public ResponseEntity<ApiResponse<WithdrawListItemResponse>> completeWithdrawal(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID withdrawRequestId
    ) {
        RoleGuard.requireRole(authenticatedMember, MemberRole.ADMIN);
        WithdrawListItemResponse response = WithdrawListItemResponse.from(
                withdrawService.completeWithdrawal(withdrawRequestId)
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{withdrawRequestId}/fail")
    @Operation(summary = "출금 송금 실패 처리", description = "처리 중(PROCESSING) 출금 요청을 실패(FAILED)로 바꾸고 출금액을 지갑에 되돌린다.")
    public ResponseEntity<ApiResponse<WithdrawListItemResponse>> failWithdrawal(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID withdrawRequestId,
            @Valid @RequestBody WithdrawFailRequest request
    ) {
        RoleGuard.requireRole(authenticatedMember, MemberRole.ADMIN);
        WithdrawListItemResponse response = WithdrawListItemResponse.from(
                withdrawService.failWithdrawal(withdrawRequestId, request.failureReason())
        );
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
