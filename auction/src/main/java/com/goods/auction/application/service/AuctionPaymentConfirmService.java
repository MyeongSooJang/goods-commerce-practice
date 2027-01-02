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
                        LocalDateTime paidAt)
    {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        Bid bid = bidRepository.findWonBid(auctionId, buyerId).orElseThrow(BidNotFoundException::new);

        if (!bid.isPaidInTime(paidAt)) {
            log.warn("결제 기한을 넘긴 결제 — 환불 요청: auctionId={}, orderId={}, paidAt={}", auctionId, orderId, paidAt);
            auctionEventPort.requestLatePaymentRefund(auctionId, orderId, buyerId);
            return;
        }
        if (!bid.isWinner()) {
            log.warn("[관리자 확인 필요] 기한 안에 결제했지만 이미 낙찰을 잃은 뒤에 결제 완료가 도착했습니다. auctionId={}, orderId={}, paidAt={}",
                     auctionId, orderId, paidAt);
            return;
        }
        if (auction.isCompleted()) {
            log.info("이미 완료된 경매의 중복 결제 완료 메시지 — 무시: auctionId={}", auctionId);
            return;
        }
        auction.complete();
        log.info("경매 낙찰 확정: auctionId={}", auctionId);
    }
}
