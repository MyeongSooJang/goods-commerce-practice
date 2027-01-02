package com.goods.auction.application.service;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.entity.BidPolicy;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class BidCreateService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionEventPort auctionEventPort;

    public Bid place(UUID auctionId, UUID bidderId, BigDecimal bidPrice) {

        Auction auction = auctionRepository.findByIdWithLock(auctionId);

        Optional<Bid> previousBid = bidRepository.findActiveByAuctionId(auctionId);

        auction.validatePendingBid(bidderId,
                                   bidPrice,
                                   previousBid.map(Bid::getBidderId).orElse(null),
                                   bidRepository.existsPendingBid(auctionId, bidderId));

        Bid bid = Bid.placePending(auction,
                                   bidderId,
                                   bidPrice);

        Bid saved = bidRepository.save(bid);

        BigDecimal bidFee = BidPolicy.calculateBidFee(saved.getBidPrice());
        auctionEventPort.requestBidFeeCharge(saved.getBidId(), auction.getAuctionId(), bidderId, bidFee);

        log.info("Bid pending: bidId={}, auctionId={}, bidderId={}, bidPrice={}",
                 saved.getBidId(), auctionId, bidderId, saved.getBidPrice());

        return saved;
    }
}
