package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.AuctionDepositHandling;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record SellerRefundCommand(
        UUID orderId,
        UUID sellerMemberId,
        UUID orderCancelRequestId,
        PaymentRefundType refundType,
        String reason,
        List<UUID> orderItemIds,
        UUID auctionId,
        AuctionDepositHandling auctionDepositHandling
) {

    public SellerRefundCommand {
        AuctionDepositHandling.validatePair(auctionId, auctionDepositHandling);
    }

    public void validateNoDuplicateItems() {
        Set<UUID> seenOrderItemIds = new HashSet<>();
        for (UUID orderItemId : orderItemIds) {
            if (!seenOrderItemIds.add(orderItemId)) {
                throw new InvalidOrderPaymentRequestException("판매자 환불 항목의 주문 항목 ID는 중복될 수 없습니다.");
            }
        }
    }
}
