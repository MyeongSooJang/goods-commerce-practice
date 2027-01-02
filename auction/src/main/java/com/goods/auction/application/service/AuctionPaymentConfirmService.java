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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionPaymentConfirmService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionEventPort auctionEventPort;

    @Transactional
    public void confirm(UUID auctionId,
                        UUID orderId,
                        UUID buyerId,
                        LocalDateTime paidAt,
                        LocalDateTime now)
    {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        Bid bid = findWonBid(auctionId, buyerId);

        if (!bid.acceptsPayment(paidAt)) {
            log.warn("낙찰로 인정할 수 없는 결제 — 주문 취소와 환불 요청: auctionId={}, orderId={}, paidAt={}", auctionId, orderId, paidAt);
            auctionEventPort.requestPaidOrderCancel(auctionId, orderId, buyerId);
            returnDeposit(bid, paidAt, now);
            return;
        }
        if (auction.isCompleted()) {
            log.info("이미 완료된 경매의 중복 결제 완료 메시지 — 무시: auctionId={}", auctionId);
            return;
        }
        auction.complete();
        log.info("경매 낙찰 확정: auctionId={}", auctionId);
    }

    @Transactional
    public void returnLostWinDeposit(UUID auctionId,
                                     UUID buyerId,
                                     LocalDateTime paidAt,
                                     LocalDateTime now)
    {
        auctionRepository.findByIdWithLock(auctionId);
        returnDeposit(findWonBid(auctionId, buyerId), paidAt, now);
    }

    private void returnDeposit(Bid bid,
                               LocalDateTime paidAt,
                               LocalDateTime now)
    {
        if (!bid.returnForfeitedDeposit(paidAt, now)) {
            log.info("보증금 반환 대상이 아닌 입찰: bidId={}, status={}, paidAt={}", bid.getBidId(), bid.getStatus(), paidAt);
            return;
        }
        auctionEventPort.requestForfeitedDepositReturn(bid);
        log.info("기한 안에 결제한 구매자의 보증금 반환 요청: bidId={}, paidAt={}", bid.getBidId(), paidAt);
    }

    private Bid findWonBid(UUID auctionId, UUID buyerId) {
        return bidRepository.findWonBid(auctionId, buyerId).orElseThrow(BidNotFoundException::new);
    }
}
