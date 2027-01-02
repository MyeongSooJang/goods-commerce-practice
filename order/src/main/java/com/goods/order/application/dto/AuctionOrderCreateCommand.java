package com.goods.order.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 낙찰 알림을 받아 경매 주문을 미리 만들 때의 입력.
 * 알림 payload가 비어 있으면 wonProduct가 null이다(기존 흐름 그대로 중복 확인 뒤에야 접근한다).
 */
public record AuctionOrderCreateCommand(
        UUID auctionId,
        UUID winnerId,
        WonProduct wonProduct
) {

    public record WonProduct(
            UUID productId,
            UUID sellerId,
            String auctionTitle,
            String thumbnailKey,
            BigDecimal finalPrice,
            BigDecimal orderPrice,
            LocalDateTime paymentDueAt
    ) {
    }
}
