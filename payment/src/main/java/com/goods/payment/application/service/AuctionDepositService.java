package com.goods.payment.application.service;

import com.goods.payment.application.dto.AuctionDepositCommand;
import com.goods.payment.application.dto.AuctionDepositResult;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.model.Money;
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
public class AuctionDepositService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final AuctionDepositRepository auctionDepositRepository;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;

    public AuctionDepositResult processAuctionDeposit(AuctionDepositCommand command) {
        LocalDateTime now = timeProvider.now();
        AuctionDeposit previousHeldAuctionDeposit = lockPreviousHeldAuctionDeposit(command.auctionId());

        Money refundedAmount = Money.ZERO;
        UUID previousBidderId = null;
        if (previousHeldAuctionDeposit != null) {
            if (previousHeldAuctionDeposit.isHeldFor(command.bidId())) {
                log.info("이미 처리된 입찰입니다. bidId={}", command.bidId());
                return new AuctionDepositResult(
                        command.bidId(),
                        command.auctionId(),
                        command.highestBidderId(),
                        command.highestBidderFee(),
                        null,
                        Money.ZERO.amount()
                );
            }
            previousHeldAuctionDeposit.validateOutbidBy(new Money(command.highestBidderFee()));
            previousBidderId = previousHeldAuctionDeposit.getBidderId();
            refundedAmount = refundPreviousBidDeposit(previousHeldAuctionDeposit, now);
            // 새 HELD INSERT 전에 이전 HELD → REFUNDED UPDATE를 DB에 강제 반영.
            // 동일 flush 안에서는 INSERT가 UPDATE보다 먼저 나가 partial unique(uk_auction_deposit_auction_id_held) 충돌이 남.
            auctionDepositRepository.flush();
        }

        Wallet highestBidderWallet = walletRepository.findByMemberIdForUpdate(command.highestBidderId())
                .orElseThrow(WalletNotFoundException::new);

        WalletTransaction holdWalletTransaction = highestBidderWallet.holdAuctionDeposit(
                idGenerator.generateUuid(),
                new Money(command.highestBidderFee()),
                command.auctionId(),
                now
        );
        walletRepository.save(highestBidderWallet);
        walletTransactionRepository.save(holdWalletTransaction);

        AuctionDeposit auctionDeposit = AuctionDeposit.hold(
                idGenerator.generateUuid(),
                command.bidId(),
                command.auctionId(),
                command.highestBidderId(),
                new Money(command.highestBidderFee()),
                holdWalletTransaction.getId(),
                now
        );
        auctionDepositRepository.save(auctionDeposit);

        log.info(
                "경매 입찰 수수료 처리 완료 auctionId={} highestBidderId={} heldAmount={} previousBidderId={} refundedAmount={}",
                command.auctionId(),
                command.highestBidderId(),
                command.highestBidderFee(),
                previousBidderId,
                refundedAmount.amount()
        );

        return new AuctionDepositResult(
                command.bidId(),
                command.auctionId(),
                command.highestBidderId(),
                command.highestBidderFee(),
                previousBidderId,
                refundedAmount.amount()
        );
    }

    private Money refundPreviousBidDeposit(
            AuctionDeposit previousAuctionDeposit,
            LocalDateTime occurredAt
    ) {
        Wallet previousBidderWallet = walletRepository.findByMemberIdForUpdate(previousAuctionDeposit.getBidderId())
                .orElseThrow(WalletNotFoundException::new);
        WalletTransaction refundWalletTransaction = previousAuctionDeposit.refundTo(
                previousBidderWallet,
                idGenerator.generateUuid(),
                occurredAt
        );
        walletRepository.save(previousBidderWallet);
        walletTransactionRepository.save(refundWalletTransaction);
        auctionDepositRepository.save(previousAuctionDeposit);
        return previousAuctionDeposit.getDepositAmount();
    }

    private AuctionDeposit lockPreviousHeldAuctionDeposit(UUID auctionId) {
        return auctionDepositRepository.findHeldByAuctionIdForUpdate(auctionId).orElse(null);
    }
}
