package com.goods.order.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.common.security.auth.util.RoleGuard;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.domain.enumtype.RefundStatus;
import com.goods.order.domain.model.FailedPaymentRefund;
import com.goods.order.presentation.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
@Tag(name = "Order Admin", description = "관리자 주문 결제 환불 처리 API")
public class OrderAdminController {

    private final OrderRefundService orderRefundService;

    @GetMapping("/failed-payment-refunds")
    @Operation(summary = "거절된 결제 환불 목록 조회", description = "환불이 거절된 주문을 실패한 시각이 오래된 것부터 보여 준다.")
    public ResponseEntity<ApiResponse<Page<FailedPaymentRefund>>> findFailedPaymentRefunds(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @ParameterObject Pageable pageable
    ) {
        RoleGuard.requireRole(authenticatedMember, MemberRole.ADMIN);
        Page<FailedPaymentRefund> response = orderRefundService.findFailedPaymentRefunds(pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{orderId}/payment-refund/retry")
    @Operation(summary = "거절된 결제 환불 다시 요청", description = "거절된 환불을 새 요청 ID로 다시 요청하고 결과 상태를 돌려준다.")
    public ResponseEntity<ApiResponse<RefundStatus>> retryPaymentRefund(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId
    ) {
        RoleGuard.requireRole(authenticatedMember, MemberRole.ADMIN);
        RefundStatus response = orderRefundService.retryPaymentRefund(orderId, authenticatedMember.memberId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
