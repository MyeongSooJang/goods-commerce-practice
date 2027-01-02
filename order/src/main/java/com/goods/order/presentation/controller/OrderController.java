package com.goods.order.presentation.controller;

import com.goods.order.application.dto.AuctionWinAcceptCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.OrderCancelResult;
import com.goods.order.application.dto.OrderCreateCommand;
import com.goods.order.application.dto.OrderDetailResult;
import com.goods.order.application.dto.OrderListItemResult;
import com.goods.order.application.dto.PaymentValidationResult;
import com.goods.order.application.service.AuctionWinAcceptService;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.application.service.OrderConfirmService;
import com.goods.order.application.service.OrderCreateService;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderType;
import com.goods.order.presentation.dto.request.PaymentValidationRequest;
import com.goods.order.presentation.dto.response.ApiResponse;
import com.goods.order.presentation.dto.response.OrderCreateResponse;
import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderCreateService orderCreateService;
    private final OrderSearchService orderSearchService;
    private final OrderRefundService orderRefundService;
    private final OrderConfirmService orderConfirmService;
    private final AuctionWinAcceptService auctionWinAcceptService;

    @PostMapping("/deposit")
    public ResponseEntity<ApiResponse<OrderCreateResponse>> createByDeposit(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody OrderCreateCommand command
    ) {
        UUID memberId = authenticatedMember.memberId();
        Order order = orderCreateService.createByDeposit(memberId, command);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(OrderCreateResponse.from(order)));
    }

    @PostMapping("/pg")
    public ResponseEntity<ApiResponse<OrderCreateResponse>> createByPg(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody OrderCreateCommand command
    ) {
        UUID memberId = authenticatedMember.memberId();
        Order order = orderCreateService.createByPg(memberId, command);
        return ResponseEntity.ok(ApiResponse.success(OrderCreateResponse.from(order)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<OrderListItemResult>>> findOrders(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(required = false) OrderType orderType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        UUID memberId = authenticatedMember.memberId();
        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(23, 59, 59) : null;
        return ResponseEntity.ok(ApiResponse.success(orderSearchService.findByMemberId(memberId, orderType, keyword, startDateTime, endDateTime, pageable)));
    }

    @GetMapping("{orderId}")
    public ResponseEntity<ApiResponse<OrderDetailResult>> getOrder(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId
    ) {
        UUID memberId = authenticatedMember.memberId();
        return ResponseEntity.ok(ApiResponse.success(orderSearchService.findOrderDetail(orderId, memberId)));
    }

    @PostMapping("/{orderId}/payment-validation")
    public ResponseEntity<ApiResponse<PaymentValidationResult>> getPaymentValidation(
            @PathVariable UUID orderId,
            @Valid @RequestBody PaymentValidationRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(orderSearchService.getPaymentValidation(orderId, request.amount())));
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<ApiResponse<OrderCancelResult>> cancelOrder(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId,
            @Valid @RequestBody OrderCancelCommand command
    ) {
        UUID memberId = authenticatedMember.memberId();
        return ResponseEntity.ok(ApiResponse.success(orderRefundService.cancelOrder(orderId, memberId, command)));
    }

    @PostMapping("/{orderId}/confirm")
    public ResponseEntity<ApiResponse<Void>> confirmOrder(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId
    ) {
        UUID memberId = authenticatedMember.memberId();
        orderConfirmService.confirm(orderId, memberId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @PostMapping("/{orderId}/items/{orderItemId}/confirm")
    public ResponseEntity<ApiResponse<Void>> confirmOrderItem(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID orderId,
            @PathVariable UUID orderItemId
    ) {
        UUID memberId = authenticatedMember.memberId();
        orderConfirmService.confirmItem(orderId, orderItemId, memberId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @PostMapping("/auction/deposit")
    public ResponseEntity<ApiResponse<OrderCreateResponse>> acceptAuctionWinByDeposit(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody AuctionWinAcceptCommand command
    ) {
        UUID memberId = authenticatedMember.memberId();
        Order order = auctionWinAcceptService.acceptWinByDeposit(memberId, command);
        return ResponseEntity.ok(ApiResponse.success(OrderCreateResponse.from(order)));
    }

    @PostMapping("/auction/pg")
    public ResponseEntity<ApiResponse<OrderCreateResponse>> acceptAuctionWinByPg(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @Valid @RequestBody AuctionWinAcceptCommand command
    ) {
        UUID memberId = authenticatedMember.memberId();
        Order order = auctionWinAcceptService.acceptWinByPg(memberId, command);
        return ResponseEntity.ok(ApiResponse.success(OrderCreateResponse.from(order)));
    }
}
