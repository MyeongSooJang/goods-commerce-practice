package com.goods.auction.application.service;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.common.exception.application.BidNotFoundException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuctionWinnerChangeService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionEventPort auctionEventPort;

    @Transactional
    public void expire(UUID auctionId, LocalDateTime now) {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        if (!auction.isPaymentExpiredAt(now)) {
            return;
        }
        Bid lostBid = findWinner(auctionId);
        lostBid.loseWin();
        changeWinner(auction, lostBid, now);
    }

    @Transactional
    public void giveUp(UUID auctionId,
                       UUID memberId,
                       LocalDateTime now)
    {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        auction.validatePendingPayment();
        Bid winningBid = findWinner(auctionId);
        winningBid.giveUp(memberId, now);
        changeWinner(auction, winningBid, now);
    }

    private Bid findWinner(UUID auctionId) {
        return bidRepository.findWinner(auctionId).orElseThrow(BidNotFoundException::new);
    }

    private void changeWinner(Auction auction,
                              Bid lostBid,
                              LocalDateTime now)
    {
        if (!lostBid.isForfeited()) {
            closeAsUnsold(auction);
            return;
        }
        auctionEventPort.requestBidFeeForfeit(lostBid);
        bidRepository.findSecondBid(auction.getAuctionId(), lostBid.getBidderId())
                .ifPresentOrElse(secondBid -> passToSecond(auction, secondBid, now),
                                 () -> closeAsUnsold(auction));
    }

    private void passToSecond(Auction auction,
                              Bid secondBid,
                              LocalDateTime now)
    {
        secondBid.inherit();
        auction.passToSecond(now);
        auctionEventPort.announceSecondWon(auction, secondBid);
    }

    private void closeAsUnsold(Auction auction) {
        auction.changeToFailed();
        auctionEventPort.announceClosedUnsold(auction);
    }
}
