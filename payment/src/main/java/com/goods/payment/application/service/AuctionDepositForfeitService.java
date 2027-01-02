package com.goods.payment.application.service;

import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import com.goods.payment.domain.enumtype.AuctionDepositForfeitureReason;
import com.goods.payment.domain.repository.AuctionDepositForfeitureRepository;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class AuctionDepositForfeitService {

    private final AuctionDepositRepository auctionDepositRepository;
    private final AuctionDepositForfeitureRepository auctionDepositForfeitureRepository;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;

    public void forfeit(UUID bidId) {
        AuctionDeposit deposit = auctionDepositRepository.findByBidIdForUpdate(bidId)
                .orElse(null);

        if (deposit == null) {
            log.error("예치금 없음 — 몰수 스킵: bidId={}", bidId);
            return;
        }

        if (!deposit.isHeld()) {
            log.warn("이미 처리된 예치금 — 몰수 스킵: bidId={}, status={}", bidId, deposit.getStatus());
            return;
        }

        forfeitDeposit(deposit, AuctionDepositForfeitureReason.UNPAID_AFTER_WIN, timeProvider.now());
    }

    public void forfeitCanceledPurchase(UUID auctionId,
                                        UUID buyerMemberId,
                                        LocalDateTime canceledAt)
    {
        auctionDepositRepository.findHeldByAuctionIdForUpdate(auctionId)
                .filter(deposit -> deposit.isHeldBy(buyerMemberId))
                .ifPresentOrElse(deposit -> forfeitDeposit(deposit,
                                                           AuctionDepositForfeitureReason.CANCELED_AFTER_PAYMENT,
                                                           canceledAt),
                                 () -> log.info("몰수할 경매 예치금 없음: auctionId={}, buyerId={}",
                                                auctionId, buyerMemberId));
    }

    private void forfeitDeposit(AuctionDeposit deposit,
                                AuctionDepositForfeitureReason reason,
                                LocalDateTime forfeitedAt)
    {
        AuctionDepositForfeiture forfeiture = deposit.forfeit(idGenerator.generateUuid(),
                                                              reason,
                                                              forfeitedAt);
        auctionDepositForfeitureRepository.save(forfeiture);
        auctionDepositRepository.save(deposit);

        log.info("경매 예치금 몰수 완료: bidId={}, auctionId={}, bidderId={}, reason={}, forfeitedAmount={}",
                deposit.getBidId(), deposit.getAuctionId(), deposit.getBidderId(), reason,
                deposit.getDepositAmount().amount());
    }
}
