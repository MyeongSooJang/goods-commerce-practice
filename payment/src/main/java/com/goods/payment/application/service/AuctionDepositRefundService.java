package com.goods.payment.application.service;

import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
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
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;

    public void refund(UUID bidId) {
        AuctionDeposit deposit = auctionDepositRepository.findByBidIdForUpdate(bidId)
                .orElse(null);

        if (deposit == null) {
            log.warn("예치금 없음 — 환불 스킵: bidId={}", bidId);
            return;
        }

        if (!deposit.isHeld()) {
            log.warn("이미 처리된 예치금 — 환불 스킵: bidId={}, status={}", bidId, deposit.getStatus());
            return;
        }

        LocalDateTime now = timeProvider.now();
        Wallet wallet = walletRepository.findByMemberIdForUpdate(deposit.getBidderId())
                .orElseThrow(WalletNotFoundException::new);

        WalletTransaction refundTransaction = deposit.refundTo(
                wallet,
                identifierGenerator.generateUuid(),
                now
        );
        walletRepository.save(wallet);
        walletTransactionRepository.save(refundTransaction);
        auctionDepositRepository.save(deposit);

        log.info("낙관락 실패 예치금 환불 완료: bidId={}, auctionId={}, bidderId={}, refundAmount={}",
                bidId, deposit.getAuctionId(), deposit.getBidderId(), deposit.getDepositAmount());
    }
}
