package com.goods.auction.application.service;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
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
    private final AuctionCloseService auctionCloseService;

    @Transactional
    @Scheduled(fixedRate = 1000 * 10)
    public void startWaitingAuctions() {
        List<Auction> auctions = auctionRepository.findStartable(LocalDateTime.now());
        auctions.forEach(Auction::start);
    }

    @Scheduled(fixedRate = 1000 * 10)
    public void endExpiredAuctions() {
        LocalDateTime now = LocalDateTime.now();
        auctionRepository.findEndableIds(now).forEach(auctionId -> closeSafely(auctionId, now));
    }

    private void closeSafely(UUID auctionId, LocalDateTime now) {
        try {
            auctionCloseService.close(auctionId, now);
        } catch (RuntimeException e) {
            log.error("경매 마감 실패 — 다음 주기에 다시 시도합니다. auctionId={}", auctionId, e);
        }
    }
}
