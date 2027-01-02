package com.goods.auction.application.service;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.entity.BidPolicy;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionCloseService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionEventPort auctionEventPort;

    @Transactional
    public void close(UUID auctionId, LocalDateTime now) {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        if (!auction.isClosableAt(now)) {
            return;
        }
        if (bidRepository.existsPendingBid(auctionId)) {
            warnIfCloseDelayed(auction, now);
            return;
        }
        bidRepository.findActiveByAuctionId(auctionId)
                .ifPresentOrElse(winningBid -> closeAsSold(auction, winningBid, now),
                                 () -> closeAsUnsold(auction));
    }

    private void closeAsSold(Auction auction,
                             Bid winningBid,
                             LocalDateTime wonAt)
    {
        BigDecimal finalPrice = winningBid.getBidPrice();
        auction.changeToPendingPayment(wonAt);
        auctionEventPort.announceAuctionWon(auction,
                                            winningBid.getBidderId(),
                                            finalPrice,
                                            BidPolicy.calculateRemainingPayment(finalPrice));
        auctionEventPort.announceClosedSold(auction, finalPrice);
    }

    private void closeAsUnsold(Auction auction) {
        auction.changeToFailed();
        auctionEventPort.announceClosedUnsold(auction);
    }

    private void warnIfCloseDelayed(Auction auction, LocalDateTime now) {
        if (auction.isCloseDelayedAt(now)) {
            log.warn("[관리자 확인 필요] 보증금 확인 결과가 오지 않아 경매 마감이 1분 넘게 지연되고 있습니다. auctionId={}, endedAt={}",
                     auction.getAuctionId(), auction.getEndedAt());
        }
    }
}
