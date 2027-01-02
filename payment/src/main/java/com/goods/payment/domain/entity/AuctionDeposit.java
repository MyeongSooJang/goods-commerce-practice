package com.goods.payment.domain.entity;

import com.goods.payment.common.exception.AuctionDepositNotHigherException;
import com.goods.payment.domain.enumtype.AuctionDepositForfeitureReason;
import com.goods.payment.domain.enumtype.AuctionDepositStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "auction_deposit", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuctionDeposit extends AssignedIdEntity {

    @Id
    @Column(name = "auction_deposit_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "bid_id", nullable = false, updatable = false)
    private UUID bidId;

    @Column(name = "auction_id", nullable = false, updatable = false)
    private UUID auctionId;

    @Column(name = "bidder_id", nullable = false, updatable = false)
    private UUID bidderId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "deposit_amount", nullable = false)
    private Money depositAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AuctionDepositStatus status;

    @Column(name = "hold_wallet_transaction_id", nullable = false, updatable = false)
    private UUID holdWalletTransactionId;

    @Column(name = "refund_wallet_transaction_id")
    private UUID refundWalletTransactionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private AuctionDeposit(
            UUID id,
            UUID bidId,
            UUID auctionId,
            UUID bidderId,
            Money depositAmount,
            AuctionDepositStatus status,
            UUID holdWalletTransactionId,
            UUID refundWalletTransactionId,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.bidId = Objects.requireNonNull(bidId);
        this.auctionId = Objects.requireNonNull(auctionId);
        this.bidderId = Objects.requireNonNull(bidderId);
        this.depositAmount = validatePositiveAmount(depositAmount);
        this.status = Objects.requireNonNull(status);
        this.holdWalletTransactionId = Objects.requireNonNull(holdWalletTransactionId);
        this.refundWalletTransactionId = refundWalletTransactionId;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static AuctionDeposit hold(
            UUID id,
            UUID bidId,
            UUID auctionId,
            UUID bidderId,
            Money depositAmount,
            UUID holdWalletTransactionId,
            LocalDateTime createdAt
    ) {
        LocalDateTime now = Objects.requireNonNull(createdAt);
        return new AuctionDeposit(
                id,
                bidId,
                auctionId,
                bidderId,
                depositAmount,
                AuctionDepositStatus.HELD,
                holdWalletTransactionId,
                null,
                now,
                now
        );
    }

    public WalletTransaction refundTo(Wallet wallet,
                                      UUID refundTransactionId,
                                      LocalDateTime refundedAt)
    {
        validateRefundable();
        if (!wallet.isOwner(bidderId)) {
            throw new IllegalArgumentException("예치금을 건 입찰자의 지갑이 아닙니다.");
        }
        WalletTransaction refundTransaction = wallet.returnAuctionDeposit(refundTransactionId,
                                                                          depositAmount,
                                                                          auctionId,
                                                                          refundedAt);
        refund(refundTransaction.getId(), refundedAt);
        return refundTransaction;
    }

    public void refund(UUID refundWalletTransactionId, LocalDateTime updatedAt) {
        validateRefundable();
        this.status = AuctionDepositStatus.REFUNDED;
        this.refundWalletTransactionId = Objects.requireNonNull(refundWalletTransactionId);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public AuctionDepositForfeiture forfeit(UUID forfeitureId,
                                            AuctionDepositForfeitureReason reason,
                                            LocalDateTime forfeitedAt)
    {
        validateHeld();
        this.status = AuctionDepositStatus.FORFEITED;
        this.updatedAt = Objects.requireNonNull(forfeitedAt);
        return AuctionDepositForfeiture.create(forfeitureId,
                                               this,
                                               reason,
                                               forfeitedAt);
    }

    public void applyTo(Escrow escrow,
                        UUID buyerMemberId,
                        LocalDateTime appliedAt)
    {
        validateApplicable(buyerMemberId);
        escrow.addAuctionDeposit(depositAmount);
        this.status = AuctionDepositStatus.APPLIED;
        this.updatedAt = Objects.requireNonNull(appliedAt);
    }

    public boolean isRefundable() {
        return isHeld() || this.status == AuctionDepositStatus.FORFEITED;
    }

    public boolean isHeld() {
        return this.status == AuctionDepositStatus.HELD;
    }

    public boolean isHeldFor(UUID bidId) {
        return isHeld() && bidId.equals(this.bidId);
    }

    public boolean isHeldBy(UUID memberId) {
        return isHeld() && bidderId.equals(memberId);
    }

    public void validateOutbidBy(Money newDepositAmount) {
        if (!newDepositAmount.isGreaterThan(depositAmount)) {
            throw new AuctionDepositNotHigherException();
        }
    }

    private void validateHeld() {
        if (!isHeld()) {
            throw new IllegalStateException("현재 HOLD 상태의 경매 예치금만 몰수할 수 있습니다.");
        }
    }

    private void validateApplicable(UUID buyerMemberId) {
        if (!isHeldBy(buyerMemberId)) {
            throw new IllegalStateException("구매자가 건 HOLD 상태의 경매 예치금만 판매 대금에 합칠 수 있습니다.");
        }
    }

    private void validateRefundable() {
        if (!isRefundable()) {
            throw new IllegalStateException("HOLD 또는 몰수 상태의 경매 예치금만 환불할 수 있습니다.");
        }
    }

    private static Money validatePositiveAmount(Money amount) {
        if (!Objects.requireNonNull(amount).isPositive()) {
            throw new IllegalArgumentException("depositAmount는 0보다 커야 합니다.");
        }
        return amount;
    }
}
