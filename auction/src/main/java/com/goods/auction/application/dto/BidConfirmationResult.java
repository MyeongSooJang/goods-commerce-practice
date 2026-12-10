package com.goods.auction.application.dto;

import java.util.List;
import java.util.UUID;

/**
 * 한 경매의 결제 성공 입찰들을 확정한 결과 중, 커밋 뒤에 외부로 알려야 하는 것들.
 *
 * @param refundTargets   취소돼 보증금 환불을 요청할 입찰
 * @param outbidBidderIds 밀려나 알림을 보낼 입찰자(밀린 순서대로)
 */
public record BidConfirmationResult(List<RefundTarget> refundTargets, List<UUID> outbidBidderIds) {

    public record RefundTarget(UUID bidId, UUID auctionId, UUID bidderId) {
    }
}
