package com.goods.payment.application.service;

import com.goods.payment.application.dto.AuctionDepositCommand;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.model.AuctionDepositLedger;
import com.goods.payment.domain.model.AuctionDepositLedger.BidFeeOutcome;
import com.goods.payment.domain.model.AuctionDepositLedger.HeldBid;
import com.goods.payment.domain.model.AuctionDepositLedger.OpeningRefund;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 같은 파티션에서 묶여 들어온 입찰 보증금 요청을 한 트랜잭션으로 처리한다.
 * 묶음 안의 처리 규칙은 {@link AuctionDepositLedger}가 갖고, 이 서비스는 조회와 저장만 한다.
 */
@Service
@Transactional
public class AuctionDepositBatchService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final AuctionDepositRepository auctionDepositRepository;
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;

    public AuctionDepositBatchService(
            WalletRepository walletRepository,
            WalletTransactionRepository walletTransactionRepository,
            AuctionDepositRepository auctionDepositRepository,
            IdentifierGenerator identifierGenerator,
            TimeProvider timeProvider
    ) {
        this.walletRepository = walletRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.auctionDepositRepository = auctionDepositRepository;
        this.identifierGenerator = identifierGenerator;
        this.timeProvider = timeProvider;
    }

    public List<BidFeeOutcome> processBatch(List<AuctionDepositCommand> commands) {
        LocalDateTime now = timeProvider.now();
        List<AuctionDeposit> openingDeposits = lockOpeningHeldDeposits(commands);
        Map<UUID, Wallet> wallets = lockWallets(commands, openingDeposits);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(wallets.values(), openingDeposits);

        List<BidFeeOutcome> outcomes = commands.stream()
                .map(command -> ledger.place(command.bidId(), command.auctionId(),
                        command.highestBidderId(), command.highestBidderFee(), now))
                .toList();

        saveOpeningRefunds(ledger.openingRefunds(), wallets, now);
        // 이전 HELD → REFUNDED UPDATE가 새 HELD INSERT보다 먼저 DB에 반영돼야 partial unique 제약에 걸리지 않는다.
        auctionDepositRepository.flush();
        saveFinalHolds(ledger.finalHolds(), wallets, now);
        wallets.values().forEach(walletRepository::save);
        return outcomes;
    }

    private List<AuctionDeposit> lockOpeningHeldDeposits(List<AuctionDepositCommand> commands) {
        return new TreeSet<>(commands.stream().map(AuctionDepositCommand::auctionId).toList()).stream()
                .map(auctionDepositRepository::findHeldByAuctionIdForUpdate)
                .flatMap(Optional::stream)
                .toList();
    }

    /** 데드락을 피하려고 회원 ID 순서로 잠근다. 지갑이 없는 회원은 장부가 실패로 처리한다. */
    private Map<UUID, Wallet> lockWallets(List<AuctionDepositCommand> commands, List<AuctionDeposit> openingDeposits) {
        TreeSet<UUID> memberIds = new TreeSet<>(commands.stream().map(AuctionDepositCommand::highestBidderId).toList());
        openingDeposits.forEach(deposit -> memberIds.add(deposit.getBidderId()));
        Map<UUID, Wallet> wallets = new HashMap<>();
        memberIds.forEach(memberId -> walletRepository.findByMemberIdForUpdate(memberId)
                .ifPresent(wallet -> wallets.put(memberId, wallet)));
        return wallets;
    }

    private void saveOpeningRefunds(List<OpeningRefund> refunds, Map<UUID, Wallet> wallets, LocalDateTime now) {
        for (OpeningRefund refund : refunds) {
            AuctionDeposit deposit = refund.deposit();
            UUID refundTransactionId = identifierGenerator.generateUuid();
            walletTransactionRepository.save(WalletTransaction.auctionDepositRefund(
                    refundTransactionId, wallets.get(deposit.getBidderId()).getWalletId(), deposit.getDepositAmount(),
                    refund.balanceAfterRefund(), deposit.getAuctionId(), now));
            deposit.refund(refundTransactionId, now);
            auctionDepositRepository.save(deposit);
        }
    }

    private void saveFinalHolds(List<HeldBid> holds, Map<UUID, Wallet> wallets, LocalDateTime now) {
        for (HeldBid hold : holds) {
            UUID holdTransactionId = identifierGenerator.generateUuid();
            walletTransactionRepository.save(WalletTransaction.auctionDepositHold(
                    holdTransactionId, wallets.get(hold.bidderId()).getWalletId(), hold.amount(),
                    hold.balanceAfterHold(), hold.auctionId(), now));
            auctionDepositRepository.save(AuctionDeposit.hold(
                    identifierGenerator.generateUuid(), hold.bidId(), hold.auctionId(), hold.bidderId(),
                    hold.amount(), holdTransactionId, now));
        }
    }
}
