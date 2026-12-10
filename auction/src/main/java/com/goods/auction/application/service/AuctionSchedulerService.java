package com.goods.auction.application.service;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.entity.BidPolicy;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionSchedulerService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionEventPort auctionEventPort;

    @Transactional
    @Scheduled(fixedRate = 1000 * 10)
    public void startWaitingAuctions() {
        List<Auction> auctions = auctionRepository.findStartable(LocalDateTime.now());
        auctions.forEach(Auction::start);
    }

    @Transactional
    @Scheduled(fixedRate = 1000 * 10)
    public void endExpiredAuctions() {
        List<Auction> auctions = auctionRepository.findEndable(LocalDateTime.now());
        auctions.forEach(this::closeExpiredAuction);
    }

    private void closeExpiredAuction(Auction auction) {
        Auction lockedAuction = auctionRepository.findByIdWithLock(auction.getAuctionId());

        if (lockedAuction.getStatus() != AuctionStatus.ONGOING) {
            return;
        }

        if (lockedAuction.getEndedAt().isAfter(LocalDateTime.now())) {
            return;
        }

        Optional<Bid> bid = bidRepository.findActiveByAuctionId(lockedAuction.getAuctionId());
        if (bid.isPresent()) {
            Bid winningBid = bid.get();
            BigDecimal finalPrice = winningBid.getBidPrice();
            BigDecimal orderPrice = finalPrice.subtract(BidPolicy.calculateBidFee(finalPrice));
            lockedAuction.changeToPendingPayment();
            auctionEventPort.announceAuctionWon(lockedAuction, winningBid.getBidderId(), finalPrice, orderPrice);
            auctionEventPort.announceClosedSold(lockedAuction, finalPrice);
        } else {
            lockedAuction.changeToFailed();
            auctionEventPort.announceClosedUnsold(lockedAuction);
        }
    }
}
