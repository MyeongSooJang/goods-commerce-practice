package com.goods.auction.application.service;

import com.goods.auction.application.event.BidFailedEvent;
import com.goods.auction.application.event.BidPlacedEvent;
import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.common.exception.application.BidNotFoundException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidFailureReason;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BidUpdateService {

    private final BidRepository bidRepository;
    private final AuctionRepository auctionRepository;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final AuctionEventPort auctionEventPort;

    @Transactional
    public void activate(UUID auctionId, UUID bidId) {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        Bid bid = bidRepository.findById(bidId).orElseThrow(BidNotFoundException::new);

        if (!bid.isPending()) {
            log.warn("이미 처리된 입찰입니다. bidId={}, status={}", bidId, bid.getStatus());
            return;
        }

        if (!auction.isHigherThanCurrentBid(bid.getBidPrice())) {
            bid.cancel();
            log.info("더 높은 입찰이 먼저 확정됨 — 입찰 취소: bidId={}", bidId);
            auctionEventPort.requestBidFeeRefund(bidId, auctionId, bid.getBidderId());
            applicationEventPublisher.publishEvent(new BidFailedEvent(bid.getBidderId(),
                                                                      BidFailureReason.HIGHER_BID_EXISTS));
            return;
        }

        Optional<Bid> previousActiveBid = bidRepository.findActiveByAuctionId(auctionId);

        bid.confirm();
        auction.updateHighestPrice(bid.getBidPrice());
        auction.extendForConfirmedBid(bid.getCreatedAt(), LocalDateTime.now());

        previousActiveBid.ifPresent(prev -> {
            prev.outbid();
            auctionEventPort.notifyOutbid(auctionId, prev.getBidderId());
        });

        applicationEventPublisher.publishEvent(new BidPlacedEvent(
                auctionId,
                bid.getBidderId(),
                bid.getBidPrice().amount(),
                auction.getEndedAt()
        ));
    }
}
