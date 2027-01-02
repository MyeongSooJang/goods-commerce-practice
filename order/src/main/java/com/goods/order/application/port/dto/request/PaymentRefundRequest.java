package com.goods.order.application.port.dto.request;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.AuctionDepositHandling;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.model.Claims;

import java.util.List;
import java.util.UUID;

public record PaymentRefundRequest(
        UUID orderId,
        UUID buyerMemberId,
        UUID orderCancelRequestId,
        PaymentRefundType refundType,
        String reason,
        List<PaymentRefundLineRequest> items,
        UUID auctionId,
        AuctionDepositHandling auctionDepositHandling
) {

    public static PaymentRefundRequest create(UUID refundRequestId, Claims claims) {
        Order order = claims.findOrder();
        List<PaymentRefundLineRequest> refundLines = claims.findOrderItems().stream()
                .map(PaymentRefundLineRequest::from)
                .toList();
        return new PaymentRefundRequest(
                order.getOrderId(),
                order.getBuyerId(),
                refundRequestId,
                claims.findRefundType(),
                claims.findReason(),
                refundLines,
                claims.findDepositAuctionId(),
                claims.findAuctionDepositHandling()
        );
    }
}
