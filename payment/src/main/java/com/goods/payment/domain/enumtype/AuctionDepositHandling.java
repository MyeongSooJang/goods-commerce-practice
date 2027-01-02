package com.goods.payment.domain.enumtype;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import java.util.UUID;

public enum AuctionDepositHandling {
    FORFEIT,
    REFUND;

    public static void validatePair(UUID auctionId, AuctionDepositHandling handling) {
        if ((auctionId == null) != (handling == null)) {
            throw new InvalidOrderPaymentRequestException("경매 ID와 보증금 처리 방법은 함께 있어야 합니다.");
        }
    }
}
