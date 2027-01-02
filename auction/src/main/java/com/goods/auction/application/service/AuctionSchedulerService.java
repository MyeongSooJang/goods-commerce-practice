package com.goods.auction.application.service;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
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
    private final AuctionWinnerChangeService auctionWinnerChangeService;
    private final AuctionPaymentReminderService auctionPaymentReminderService;

    @Transactional
    @Scheduled(fixedRate = 1000 * 10)
    public void startWaitingAuctions() {
        List<Auction> auctions = auctionRepository.findStartable(LocalDateTime.now());
        auctions.forEach(Auction::start);
    }

    @Scheduled(fixedRate = 1000 * 10)
    public void endExpiredAuctions() {
        LocalDateTime now = LocalDateTime.now();
        runSafely("경매 마감", auctionRepository.findEndableIds(now), auctionCloseService::close, now);
    }

    @Scheduled(fixedRate = 1000 * 10)
    public void expireUnpaidWins() {
        LocalDateTime now = LocalDateTime.now();
        runSafely("미결제 낙찰 만료", auctionRepository.findPaymentExpiredIds(now), auctionWinnerChangeService::expire, now);
    }

    @Scheduled(fixedRate = 1000 * 60)
    public void remindPayments() {
        LocalDateTime now = LocalDateTime.now();
        runSafely("결제 기한 알림", auctionRepository.findPaymentReminderIds(now), auctionPaymentReminderService::remind, now);
    }

    private void runSafely(String taskName,
                           List<UUID> auctionIds,
                           BiConsumer<UUID, LocalDateTime> task,
                           LocalDateTime now)
    {
        auctionIds.forEach(auctionId -> {
            try {
                task.accept(auctionId, now);
            } catch (RuntimeException e) {
                log.error("{} 실패 — 다음 주기에 다시 시도합니다. auctionId={}", taskName, auctionId, e);
            }
        });
    }
}
