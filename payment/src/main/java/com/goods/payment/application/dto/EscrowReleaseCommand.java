package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.ConfirmationType;
import java.util.UUID;

public record EscrowReleaseCommand(
        UUID orderId,
        UUID sellerMemberId,
        ConfirmationType confirmationType,
        UUID auctionId,
        UUID buyerMemberId
) {

    public EscrowReleaseCommand {
        if (orderId == null) {
            throw new InvalidOrderPaymentRequestException("주문 ID는 필수입니다.");
        }
        if (sellerMemberId == null) {
            throw new InvalidOrderPaymentRequestException("판매자 회원 ID는 필수입니다.");
        }
        if (confirmationType == null) {
            throw new InvalidOrderPaymentRequestException("구매 확정 유형은 필수입니다.");
        }
    }

    public boolean isAuctionPurchase() {
        return auctionId != null && buyerMemberId != null;
    }
}
