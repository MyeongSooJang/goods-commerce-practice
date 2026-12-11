package com.goods.payment.domain.model;

import com.goods.payment.common.exception.CustomException;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.service.IdentifierGenerator;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 한 묶음의 입찰 보증금 요청을 접수 순서대로 메모리에서 반영하는 장부다.
 * 요청 하나를 처리하는 규칙은 기존 순차 처리와 같다:
 * 경매의 이전 HELD를 환불하고, 입찰자 잔액을 확인한 뒤, 새 보증금을 잡는다. 실패하면 아무것도 바꾸지 않는다.
 * 묶음 안에서 잡았다가 바로 환불되는 중간 입찰은 기록 대상에 남지 않는다.
 */
public class AuctionDepositLedger {

    public record HeldBid(UUID bidId, UUID auctionId, UUID bidderId, BigDecimal amount, WalletTransaction holdTransaction) {
    }

    public record OpeningRefund(AuctionDeposit deposit, WalletTransaction refundTransaction) {
    }

    public record BidFeeOutcome(UUID bidId, UUID auctionId, CustomException failure) {

        public boolean isSucceeded() {
            return failure == null;
        }
    }

    /** 경매의 현재 HELD. openingDeposit이 있으면 묶음 시작 전부터 DB에 있던 보증금이다. */
    private record CurrentHold(UUID bidId, UUID bidderId, BigDecimal amount, WalletTransaction holdTransaction,
                               AuctionDeposit openingDeposit) {
    }

    private final Map<UUID, Wallet> walletsByMemberId = new HashMap<>();
    private final Map<UUID, CurrentHold> holdByAuctionId = new LinkedHashMap<>();
    private final List<OpeningRefund> openingRefunds = new ArrayList<>();
    private final IdentifierGenerator identifierGenerator;

    private AuctionDepositLedger(
            Collection<Wallet> wallets,
            Collection<AuctionDeposit> openingHeldDeposits,
            IdentifierGenerator identifierGenerator
    ) {
        this.identifierGenerator = identifierGenerator;
        wallets.forEach(wallet -> walletsByMemberId.put(wallet.getMemberId(), wallet));
        openingHeldDeposits.forEach(deposit -> holdByAuctionId.put(deposit.getAuctionId(),
                new CurrentHold(deposit.getBidId(), deposit.getBidderId(), deposit.getDepositAmount(), null, deposit)));
    }

    public static AuctionDepositLedger open(
            Collection<Wallet> wallets,
            Collection<AuctionDeposit> openingHeldDeposits,
            IdentifierGenerator identifierGenerator
    ) {
        return new AuctionDepositLedger(wallets, openingHeldDeposits, identifierGenerator);
    }

    public BidFeeOutcome place(UUID bidId, UUID auctionId, UUID bidderId, BigDecimal fee, LocalDateTime now) {
        CurrentHold previous = holdByAuctionId.get(auctionId);
        Wallet previousWallet = previous == null ? null : walletsByMemberId.get(previous.bidderId());
        Wallet bidderWallet = walletsByMemberId.get(bidderId);
        if ((previous != null && previousWallet == null) || bidderWallet == null) {
            return failed(bidId, auctionId, new WalletNotFoundException());
        }
        Money holdAmount = new Money(fee.longValueExact());
        Money pendingRefund = isRefundedToBidder(previous, bidderId) ? new Money(previous.amount().longValueExact()) : Money.ZERO;
        if (!bidderWallet.canCover(holdAmount, pendingRefund)) {
            return failed(bidId, auctionId, new InsufficientWalletBalanceException());
        }

        if (previous != null) {
            WalletTransaction refundTransaction = previousWallet.returnAuctionDeposit(
                    identifierGenerator.generateUuid(), new Money(previous.amount().longValueExact()), auctionId, now);
            recordOpeningRefund(previous, refundTransaction);
        }
        WalletTransaction holdTransaction = bidderWallet.holdAuctionDeposit(
                identifierGenerator.generateUuid(), holdAmount, auctionId, now);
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
