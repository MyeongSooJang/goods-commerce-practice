package com.goods.settlement.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.settlement.application.dto.SettlementRequestCommand;
import com.goods.settlement.application.service.RequestableSettlementItemService;
import com.goods.settlement.application.service.SettlementRequestService;
import com.goods.settlement.presentation.dto.request.SettlementItemSelectionRequest;
import com.goods.settlement.presentation.dto.response.ApiResponse;
import com.goods.settlement.presentation.dto.response.RequestableSettlementItemResponse;
import com.goods.settlement.presentation.dto.response.SettlementRequestResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/settlements/seller")
@Tag(name = "Seller Settlement Request", description = "판매자 정산 요청 API")
@RequiredArgsConstructor
public class SellerSettlementRequestController {

    private final RequestableSettlementItemService requestableSettlementItemService;
    private final SettlementRequestService settlementRequestService;

    @GetMapping("/requestable-items")
    @Operation(summary = "정산 요청 가능한 항목 조회")
    public ResponseEntity<ApiResponse<List<RequestableSettlementItemResponse>>> findRequestableItems(
            @CurrentMember AuthenticatedMember authenticatedMember
    ) {
        validateSellerRole(authenticatedMember);

        List<RequestableSettlementItemResponse> response = requestableSettlementItemService
                .findRequestableItems(authenticatedMember.memberId()).stream()
                .map(RequestableSettlementItemResponse::new)
                .toList();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/requests")
    @Operation(summary = "선택한 항목 정산 요청")
    public ResponseEntity<ApiResponse<SettlementRequestResponse>> requestSettlement(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody SettlementItemSelectionRequest request
    ) {
        validateSellerRole(authenticatedMember);

        SettlementRequestResponse response = new SettlementRequestResponse(
                settlementRequestService.requestSettlement(
                        new SettlementRequestCommand(authenticatedMember.memberId(), request.settlementItemIds())
                )
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PostMapping("/requests/all")
    @Operation(summary = "정산 가능한 항목 전체 정산 요청")
    public ResponseEntity<ApiResponse<SettlementRequestResponse>> requestAllSettlement(
            @CurrentMember AuthenticatedMember authenticatedMember
    ) {
        validateSellerRole(authenticatedMember);

        SettlementRequestResponse response = new SettlementRequestResponse(
                settlementRequestService.requestAllSettlement(authenticatedMember.memberId())
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    private void validateSellerRole(AuthenticatedMember authenticatedMember) {
        if (authenticatedMember.role() != MemberRole.SELLER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "seller role is required.");
        }
    }
}
