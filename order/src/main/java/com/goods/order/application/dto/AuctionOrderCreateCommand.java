package com.goods.order.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** 낙찰 알림을 받아 경매 주문을 미리 만들 때의 입력. */
public record AuctionOrderCreateCommand(
        UUID auctionId,
        UUID winnerId,
        UUID productId,
        UUID sellerId,
        String auctionTitle,
        String thumbnailKey,
        BigDecimal orderPrice
) {
}
