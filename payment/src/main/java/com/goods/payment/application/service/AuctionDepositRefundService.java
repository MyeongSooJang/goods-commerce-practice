package com.goods.payment.application.service;

import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.repository.AuctionDepositForfeitureRepository;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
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
public class AuctionDepositRefundService {

    private final AuctionDepositRepository auctionDepositRepository;
    private final AuctionDepositForfeitureRepository auctionDepositForfeitureRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;

    public void refund(UUID bidId) {
        AuctionDeposit deposit = auctionDepositRepository.findByBidIdForUpdate(bidId)
                .orElse(null);

        if (deposit == null) {
            log.warn("예치금 없음 — 환불 스킵: bidId={}", bidId);
            return;
        }

        if (!deposit.isRefundable()) {
            log.warn("이미 처리된 예치금 — 환불 스킵: bidId={}, status={}", bidId, deposit.getStatus());
            return;
        }

        LocalDateTime now = timeProvider.now();
        Wallet wallet = walletRepository.findByMemberIdForUpdate(deposit.getBidderId())
                .orElseThrow(WalletNotFoundException::new);

        WalletTransaction refundTransaction = deposit.refundTo(
                wallet,
                idGenerator.generateUuid(),
                now
        );
        walletRepository.save(wallet);
        walletTransactionRepository.save(refundTransaction);
        auctionDepositRepository.save(deposit);
        auctionDepositForfeitureRepository.findByAuctionDepositId(deposit.getId())
                .ifPresent(forfeiture -> recordReturn(forfeiture, now));

        log.info("경매 예치금 환불 완료: bidId={}, auctionId={}, bidderId={}, refundAmount={}",
                bidId, deposit.getAuctionId(), deposit.getBidderId(), deposit.getDepositAmount().amount());
    }

    private void recordReturn(AuctionDepositForfeiture forfeiture, LocalDateTime returnedAt) {
        forfeiture.recordReturn(returnedAt);
        auctionDepositForfeitureRepository.save(forfeiture);
    }
}
