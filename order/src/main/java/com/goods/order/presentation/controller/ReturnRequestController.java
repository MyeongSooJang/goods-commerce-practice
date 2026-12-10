package com.goods.order.presentation.controller;

import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.dto.ReturnInspectResult;
import com.goods.order.application.dto.ReturnRequestListItemResult;
import com.goods.order.application.service.ReturnInspectService;
import com.goods.order.application.service.ReturnRequestSearchService;
import com.goods.order.domain.enumtype.ReturnRequestStatus;
import com.goods.order.presentation.dto.response.ApiResponse;
import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/return-requests")
@RequiredArgsConstructor
public class ReturnRequestController {

    private final ReturnInspectService returnInspectService;
    private final ReturnRequestSearchService returnRequestSearchService;

    @GetMapping("/seller")
    public ResponseEntity<ApiResponse<Page<ReturnRequestListItemResult>>> findForSeller(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(required = false) ReturnRequestStatus status,
            @ParameterObject Pageable pageable
    ) {
        UUID sellerMemberId = authenticatedMember.memberId();
        Page<ReturnRequestListItemResult> response =
                returnRequestSearchService.findForSeller(sellerMemberId, status, pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{returnRequestId}/inspect")
    public ResponseEntity<ApiResponse<ReturnInspectResult>> inspect(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID returnRequestId,
            @Valid @RequestBody ReturnInspectCommand command
    ) {
        UUID sellerMemberId = authenticatedMember.memberId();
        ReturnInspectResult response = returnInspectService.inspect(returnRequestId, sellerMemberId, command);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
