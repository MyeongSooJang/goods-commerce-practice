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
public class AuctionPaymentReminderService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionEventPort auctionEventPort;

    @Transactional
    public void remind(UUID auctionId, LocalDateTime now) {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        if (!auction.isPaymentReminderDueAt(now)) {
            return;
        }
        Bid winningBid = bidRepository.findWinner(auctionId).orElseThrow(BidNotFoundException::new);
        auction.markPaymentReminded(now);
        auctionEventPort.remindPayment(auction, winningBid);
    }
}
