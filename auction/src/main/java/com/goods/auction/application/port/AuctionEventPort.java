package com.goods.auction.application.port;

import com.goods.auction.domain.entity.Auction;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * auction이 다른 서비스에 알리는 메시지 목록이다.
 * 토픽, 메시지 형식, outbox에 저장할지 바로 보낼지는 구현체가 정한다.
 */
public interface AuctionEventPort {

    /** payment에 입찰 보증금 처리를 요청한다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void requestBidFeeCharge(UUID bidId, UUID auctionId, UUID bidderId, BigDecimal fee);

    /** payment에 취소된 입찰의 보증금 환불을 요청한다. */
    void requestBidFeeRefund(UUID bidId, UUID auctionId, UUID bidderId);

    /** 더 높은 입찰에 밀린 입찰자에게 알린다. */
    void notifyOutbid(UUID auctionId, UUID outbidBidderId);

    /** 낙찰을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceAuctionWon(Auction auction, UUID winnerId, BigDecimal finalPrice, BigDecimal orderPrice);

    /** 판매자에게 경매가 낙찰로 끝났음을 알린다. */
    void announceClosedSold(Auction auction, BigDecimal finalPrice);

    /** 판매자에게 경매가 유찰로 끝났음을 알린다. */
    void announceClosedUnsold(Auction auction);
}
