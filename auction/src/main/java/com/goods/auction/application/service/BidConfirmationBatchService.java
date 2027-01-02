package com.goods.auction.application.service;

import com.goods.auction.application.dto.BidConfirmationResult;
import com.goods.auction.application.dto.BidConfirmationResult.RefundTarget;
import com.goods.auction.application.event.BidFailedEvent;
import com.goods.auction.application.event.BidPlacedEvent;
import com.goods.auction.common.exception.application.BidNotFoundException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.model.BidConfirmationLedger;
import com.goods.auction.domain.enumtype.BidFailureReason;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 한 경매의 결제 성공 입찰들을 한 트랜잭션으로 확정한다.
 * 확정 규칙은 {@link BidConfirmationLedger}가 갖고, 이 서비스는 조회와 이벤트 등록만 한다.
 * 환불 요청·밀림 알림은 결과로 돌려주고, 호출자가 커밋 뒤에 발행한다.
 */
@Service
@RequiredArgsConstructor
public class BidConfirmationBatchService {

    private final BidRepository bidRepository;
    private final AuctionRepository auctionRepository;
    private final ApplicationEventPublisher applicationEventPublisher;

    /** bidIds는 결과가 도착한 순서이며, 같은 입찰이 중복으로 들어 있어도 된다. */
    @Retryable(retryFor = ObjectOptimisticLockingFailureException.class, maxAttempts = 3,
            backoff = @Backoff(delay = 50, multiplier = 2))
    @Transactional
    public BidConfirmationResult confirmAll(UUID auctionId, List<UUID> bidIds) {
        Auction auction = auctionRepository.findById(auctionId);
        Map<UUID, Bid> bidsById = bidRepository.findAllByBidIds(bidIds).stream()
                .collect(Collectors.toMap(Bid::getBidId, Function.identity()));
        Bid activeBid = bidRepository.findActiveByAuctionId(auctionId).orElse(null);
        BidConfirmationLedger ledger = BidConfirmationLedger.open(auction, activeBid);

        LocalDateTime now = LocalDateTime.now();
        for (UUID bidId : bidIds) {
            ledger.apply(findLoadedBid(bidsById, bidId), now);
        }

        // 가격 방송은 BidBroadcastListener가 커밋 뒤(AFTER_COMMIT)에 보낸다.
        ledger.confirmations().forEach(confirmation -> applicationEventPublisher.publishEvent(new BidPlacedEvent(
                auctionId, confirmation.bid().getBidderId(), confirmation.bid().getBidPrice(), confirmation.endedAt())));

        ledger.canceledBids().forEach(bid -> applicationEventPublisher.publishEvent(
                new BidFailedEvent(bid.getBidderId(), BidFailureReason.HIGHER_BID_EXISTS)));

        List<RefundTarget> refundTargets = ledger.canceledBids().stream()
                .map(bid -> new RefundTarget(bid.getBidId(), auctionId, bid.getBidderId()))
                .toList();
        List<UUID> outbidBidderIds = ledger.outbidBids().stream().map(Bid::getBidderId).toList();
        return new BidConfirmationResult(refundTargets, outbidBidderIds);
    }

    private Bid findLoadedBid(Map<UUID, Bid> bidsById, UUID bidId) {
        Bid bid = bidsById.get(bidId);
        if (bid == null) {
            throw new BidNotFoundException();
        }
        return bid;
    }
}
