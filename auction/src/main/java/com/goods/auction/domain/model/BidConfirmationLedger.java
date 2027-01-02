package com.goods.auction.domain.model;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 한 경매의 결제 성공 입찰들을 접수 순서대로 확정하는 장부다.
 * 입찰 하나에 적용하는 규칙은 건별 확정과 같다:
 * PENDING이 아니면(중복 결과) 건너뛰고, 현재 최고가 이하면 취소하고,
 * 더 높으면 확정한 뒤 최고가를 갱신하고 종료 임박 시 시간을 늘리며 직전 최고 입찰을 밀어낸다.
 */
public class BidConfirmationLedger {

    /** 확정된 입찰과, 확정 직후의 경매 종료 시각(가격 방송에 쓴다). */
    public record Confirmation(Bid bid, LocalDateTime endedAt) {
    }

    private final Auction auction;
    private Bid activeBid;
    private final List<Confirmation> confirmations = new ArrayList<>();
    private final List<Bid> outbidBids = new ArrayList<>();
    private final List<Bid> canceledBids = new ArrayList<>();

    private BidConfirmationLedger(Auction auction, Bid activeBid) {
        this.auction = auction;
        this.activeBid = activeBid;
    }

    /** activeBid는 묶음 시작 시점의 ACTIVE 입찰이며 없으면 null이다. */
    public static BidConfirmationLedger open(Auction auction, Bid activeBid) {
        return new BidConfirmationLedger(auction, activeBid);
    }

    public void apply(Bid bid, LocalDateTime now) {
        if (!bid.isPending()) {
            return;
        }
        if (!auction.isHigherThanCurrentBid(bid.getBidPrice())) {
            bid.cancel();
            canceledBids.add(bid);
            return;
        }
        bid.confirm();
        auction.updateHighestPrice(bid.getBidPrice());
        auction.extendForConfirmedBid(bid.getCreatedAt(), now);
        outbidPreviousActiveBid();
        activeBid = bid;
        confirmations.add(new Confirmation(bid, auction.getEndedAt()));
    }

    public List<Confirmation> confirmations() {
        return List.copyOf(confirmations);
    }

    public List<Bid> outbidBids() {
        return List.copyOf(outbidBids);
    }

    public List<Bid> canceledBids() {
        return List.copyOf(canceledBids);
    }

    private void outbidPreviousActiveBid() {
        if (activeBid != null) {
            activeBid.outbid();
            outbidBids.add(activeBid);
        }
    }
}
