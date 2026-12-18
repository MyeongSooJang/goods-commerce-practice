package com.goods.settlement.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.settlement.application.service.SettlementPayoutService;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.presentation.dto.request.ManualFailedPayoutRequest;
import com.goods.settlement.presentation.dto.response.ApiResponse;
import com.goods.settlement.presentation.dto.response.ManualFailedPayoutResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settlements")
@Tag(name = "Settlement Ops", description = "정산 운영 조치 API")
@RequiredArgsConstructor
public class SettlementOpsController {

    private final SettlementPayoutService settlementPayoutService;

    @PostMapping("/failed-payout/manual-retry")
    @Operation(summary = "FAILED 정산건 수동 재지급 요청")
    public ResponseEntity<ApiResponse<?>> requestManualFailedPayout(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestBody ManualFailedPayoutRequest request
    ) {
        String rawSettlementId = request == null ? null : request.settlementId();
        if (rawSettlementId == null || rawSettlementId.isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.fail(ErrorCode.INVALID_INPUT_VALUE, "settlementId is required."));
        }

        final UUID settlementId;
        try {
            settlementId = UUID.fromString(rawSettlementId);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.fail(ErrorCode.INVALID_INPUT_VALUE, "settlementId must be UUID format."));
        }

        settlementPayoutService.retryManually(settlementId);

        return ResponseEntity.ok(ApiResponse.success(ManualFailedPayoutResponse.requested(settlementId)));
    }
}
