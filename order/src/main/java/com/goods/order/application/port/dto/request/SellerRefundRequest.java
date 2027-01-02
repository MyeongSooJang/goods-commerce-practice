package com.goods.order.application.port.dto.request;

import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.enumtype.AuctionDepositHandling;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.model.Claims;

import java.util.List;
import java.util.UUID;

public record SellerRefundRequest(
        UUID orderId,
        UUID sellerMemberId,
        UUID orderCancelRequestId,
        PaymentRefundType refundType,
        String reason,
        List<UUID> orderItemIds,
        UUID auctionId,
        AuctionDepositHandling auctionDepositHandling
) {

    public static SellerRefundRequest create(UUID refundRequestId, Claims claims) {
        List<UUID> orderItemIds = claims.findOrderItems().stream()
                .map(OrderItem::getOrderItemId)
                .toList();
        return new SellerRefundRequest(
                claims.findOrder().getOrderId(),
                claims.findSellerId(),
                refundRequestId,
                claims.findRefundType(),
                claims.findReason(),
                orderItemIds,
                claims.findDepositAuctionId(),
                claims.findAuctionDepositHandling()
        );
    }
}
