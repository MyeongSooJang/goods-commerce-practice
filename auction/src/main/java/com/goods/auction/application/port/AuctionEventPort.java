package com.goods.auction.application.port;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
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
    void announceAuctionWon(Auction auction, Bid winningBid);

    /** 2위가 낙찰을 승계했음을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceRunnerUpWon(Auction auction, Bid runnerUpBid);

    /** 결제 기한이 다가온 낙찰자에게 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void remindPayment(Auction auction, Bid winningBid);

    /** payment에 보증금 몰수를 요청한다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void requestBidFeeForfeit(Bid forfeitedBid);

    /** 기한을 넘긴 결제의 환불을 요청한다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void requestLatePaymentRefund(UUID auctionId, UUID orderId, UUID buyerId);

    /** 판매자에게 경매가 낙찰로 끝났음을 알린다. */
    void announceClosedSold(Auction auction, BigDecimal finalPrice);

    /** 경매가 유찰로 끝났음을 알린다. 판매자 알림과 상품 재고 복원에 쓰인다. */
    void announceClosedUnsold(Auction auction);
}
