package com.goods.payment.domain.model;

import com.goods.payment.common.exception.AuctionDepositNotHigherException;
import com.goods.payment.common.exception.CustomException;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.service.IdGenerator;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

/**
 * 한 묶음의 입찰 보증금 요청을 접수 순서대로 메모리에서 반영하는 장부다.
 * 요청 하나를 처리하는 규칙은 기존 순차 처리와 같다:
 * 이미 잡힌 입찰의 중복 요청은 그대로 성공시키고, 이전 HELD보다 크지 않은 보증금은 거절한다.
 * 그 외에는 경매의 이전 HELD를 환불하고, 입찰자 잔액을 확인한 뒤, 새 보증금을 잡는다. 실패하면 아무것도 바꾸지 않는다.
 * 묶음 안에서 잡았다가 바로 환불되는 중간 입찰은 기록 대상에 남지 않는다.
 */
@Slf4j
public class AuctionDepositLedger {

    public record HeldBid(UUID bidId, UUID auctionId, UUID bidderId, Money amount, WalletTransaction holdTransaction) {
    }

    public record OpeningRefund(AuctionDeposit deposit, WalletTransaction refundTransaction) {
    }

    public record BidFeeOutcome(UUID bidId, UUID auctionId, CustomException failure) {

        public boolean isSucceeded() {
            return failure == null;
        }
    }

    /** 경매의 현재 HELD. openingDeposit이 있으면 묶음 시작 전부터 DB에 있던 보증금이다. */
    private record CurrentHold(UUID bidId, UUID bidderId, Money amount, WalletTransaction holdTransaction,
                               AuctionDeposit openingDeposit) {
    }

    private final Map<UUID, Wallet> walletsByMemberId = new HashMap<>();
    private final Map<UUID, CurrentHold> holdByAuctionId = new LinkedHashMap<>();
    private final List<OpeningRefund> openingRefunds = new ArrayList<>();
    private final IdGenerator idGenerator;

    private AuctionDepositLedger(
            Collection<Wallet> wallets,
            Collection<AuctionDeposit> openingHeldDeposits,
            IdGenerator idGenerator
    ) {
        this.idGenerator = idGenerator;
        wallets.forEach(wallet -> walletsByMemberId.put(wallet.getMemberId(), wallet));
        openingHeldDeposits.forEach(deposit -> holdByAuctionId.put(deposit.getAuctionId(),
                new CurrentHold(deposit.getBidId(), deposit.getBidderId(), deposit.getDepositAmount(), null, deposit)));
    }

    public static AuctionDepositLedger open(
            Collection<Wallet> wallets,
            Collection<AuctionDeposit> openingHeldDeposits,
            IdGenerator idGenerator
    ) {
        return new AuctionDepositLedger(wallets, openingHeldDeposits, idGenerator);
    }

    public BidFeeOutcome place(UUID bidId, UUID auctionId, UUID bidderId, Money fee, LocalDateTime now) {
        CurrentHold previous = holdByAuctionId.get(auctionId);
        if (isHeldFor(previous, bidId)) {
            log.info("이미 처리된 입찰입니다. bidId={}", bidId);
            return new BidFeeOutcome(bidId, auctionId, null);
        }
        if (isNotOutbidBy(previous, fee)) {
            return failed(bidId, auctionId, new AuctionDepositNotHigherException());
        }
        Wallet previousWallet = previous == null ? null : walletsByMemberId.get(previous.bidderId());
        Wallet bidderWallet = walletsByMemberId.get(bidderId);
        if ((previous != null && previousWallet == null) || bidderWallet == null) {
            return failed(bidId, auctionId, new WalletNotFoundException());
        }
        Money pendingRefund = isRefundedToBidder(previous, bidderId) ? previous.amount() : Money.ZERO;
        if (!bidderWallet.canCover(fee, pendingRefund)) {
            return failed(bidId, auctionId, new InsufficientWalletBalanceException());
        }

        if (previous != null) {
            WalletTransaction refundTransaction = previousWallet.returnAuctionDeposit(
                    idGenerator.generateUuid(), previous.amount(), auctionId, now);
            recordOpeningRefund(previous, refundTransaction);
        }
        WalletTransaction holdTransaction = bidderWallet.holdAuctionDeposit(
                idGenerator.generateUuid(), fee, auctionId, now);
        holdByAuctionId.put(auctionId, new CurrentHold(bidId, bidderId, fee, holdTransaction, null));
        return new BidFeeOutcome(bidId, auctionId, null);
    }

    /** DB에 있던 HELD 중 이번 묶음에서 환불된 것. */
    public List<OpeningRefund> openingRefunds() {
        return List.copyOf(openingRefunds);
    }

    /** 경매별로 이번 묶음에서 새로 잡은 최종 HELD. */
    public List<HeldBid> finalHolds() {
        List<HeldBid> holds = new ArrayList<>();
        holdByAuctionId.forEach((auctionId, hold) -> {
            if (hold.openingDeposit() == null) {
                holds.add(new HeldBid(hold.bidId(), auctionId, hold.bidderId(), hold.amount(), hold.holdTransaction()));
            }
        });
        return holds;
    }

    private boolean isHeldFor(CurrentHold previous, UUID bidId) {
        return previous != null && bidId.equals(previous.bidId());
    }

    private boolean isNotOutbidBy(CurrentHold previous, Money fee) {
        return previous != null && !fee.isGreaterThan(previous.amount());
    }

    private boolean isRefundedToBidder(CurrentHold previous, UUID bidderId) {
        return previous != null && previous.bidderId().equals(bidderId);
    }

    private void recordOpeningRefund(CurrentHold previous, WalletTransaction refundTransaction) {
        if (previous.openingDeposit() != null) {
            openingRefunds.add(new OpeningRefund(previous.openingDeposit(), refundTransaction));
        }
    }

    private BidFeeOutcome failed(UUID bidId, UUID auctionId, CustomException failure) {
        return new BidFeeOutcome(bidId, auctionId, failure);
    }
}
