package com.goods.auction.domain.entity;

import com.goods.auction.common.exception.domain.BidNotActiveException;
import com.goods.auction.common.exception.domain.InvalidBidPriceException;
import com.goods.auction.common.exception.domain.NotAuctionWinnerException;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.model.Money;
import com.goods.auction.domain.model.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "bid")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Bid {

    @Id
    @Column(name = "bid_id", nullable = false, updatable = false)
    private UUID bidId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "auction_id", nullable = false)
    private Auction auction;

    @Column(name = "bidder_id", nullable = false)
    private UUID bidderId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "bid_price", nullable = false)
    private Money bidPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private BidStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "missed_payment_due_at")
    private LocalDateTime missedPaymentDueAt;

    @Column(name = "gave_up_at")
    private LocalDateTime gaveUpAt;

    @Column(name = "deposit_return_requested_at")
    private LocalDateTime depositReturnRequestedAt;

    private Bid(
            UUID bidId,
            Auction auction,
            UUID bidderId,
            Money bidPrice,
            BidStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.bidId = Objects.requireNonNull(bidId);
        this.auction = Objects.requireNonNull(auction);
        this.bidderId = Objects.requireNonNull(bidderId);
        this.bidPrice = Objects.requireNonNull(bidPrice);
        this.status = Objects.requireNonNull(status);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static Bid place(Auction auction, UUID bidderId, Money bidPrice) {
        validateBidPrice(bidPrice);
        LocalDateTime now = LocalDateTime.now();
        return new Bid(
                UUID.randomUUID(),
                auction,
                bidderId,
                bidPrice,
                BidStatus.ACTIVE,
                now,
                now
        );
    }

    public static Bid placePending(Auction auction,
                                   UUID bidderId,
                                   Money bidPrice,
                                   LocalDateTime receivedAt)
    {
        validateBidPrice(bidPrice);
        return new Bid(
                UUID.randomUUID(),
                auction,
                bidderId,
                bidPrice,
                BidStatus.PENDING,
                receivedAt,
                receivedAt
        );
    }

    public void confirm() {
        if (this.status != BidStatus.PENDING) {
            throw new IllegalStateException("대기 상태의 입찰만 확정할 수 있습니다");
        }
        this.status = BidStatus.ACTIVE;
        this.updatedAt = LocalDateTime.now();
    }

    public void outbid() {
        if (this.status == BidStatus.OUTBID) {
            return;
        }
        if (this.status != BidStatus.ACTIVE) {
            throw new BidNotActiveException();
        }
        this.status = BidStatus.OUTBID;
        this.updatedAt = LocalDateTime.now();
    }

    public void win() {
        if (this.status != BidStatus.ACTIVE) {
            throw new IllegalStateException("활성 상태의 입찰만 낙찰 처리할 수 있습니다");
        }
        this.status = BidStatus.WINNING;
        this.updatedAt = LocalDateTime.now();
    }

    public void cancel() {
        if (this.status != BidStatus.PENDING && this.status != BidStatus.WINNING) {
            throw new IllegalStateException("대기 또는 낙찰 상태의 입찰만 취소할 수 있습니다");
        }
        this.status = BidStatus.CANCELED;
        this.updatedAt = LocalDateTime.now();
    }

    public void inherit() {
        if (this.status != BidStatus.OUTBID) {
            throw new IllegalStateException("밀려난 입찰만 낙찰을 승계할 수 있습니다");
        }
        this.status = BidStatus.INHERITED;
        this.updatedAt = LocalDateTime.now();
    }

    public void loseWin() {
        if (!isWinner()) {
            throw new NotAuctionWinnerException();
        }
        this.status = isInherited() ? BidStatus.LAPSED : BidStatus.FORFEITED;
        this.missedPaymentDueAt = this.auction.getPaymentDueAt();
        this.updatedAt = LocalDateTime.now();
    }

    public void giveUp(UUID memberId, LocalDateTime now) {
        validateWinner(memberId);
        loseWin();
        this.gaveUpAt = now;
    }

    public boolean acceptsPayment(LocalDateTime paidAt) {
        return isWinner() && isPaidInTime(paidAt);
    }

    public boolean returnForfeitedDeposit(LocalDateTime paidAt, LocalDateTime now) {
        if (!isDepositReturnable(paidAt)) {
            return false;
        }
        this.depositReturnRequestedAt = now;
        this.updatedAt = now;
        return true;
    }

    private boolean isDepositReturnable(LocalDateTime paidAt) {
        return isForfeited()
                && this.gaveUpAt == null
                && this.depositReturnRequestedAt == null
                && isPaidInTime(paidAt);
    }

    private void validateWinner(UUID memberId) {
        if (!isWinner() || !this.bidderId.equals(memberId)) {
            throw new NotAuctionWinnerException();
        }
    }

    public boolean isWinner() {
        return isActive() || isInherited();
    }

    public boolean isForfeited() {
        return this.status == BidStatus.FORFEITED;
    }

    private boolean isInherited() {
        return this.status == BidStatus.INHERITED;
    }

    public Money paymentAmount() {
        return isInherited() ? this.bidPrice : BidPolicy.calculateRemainingPayment(this.bidPrice);
    }

    public boolean isPaidInTime(LocalDateTime paidAt) {
        LocalDateTime dueAt = this.missedPaymentDueAt == null
                ? this.auction.getPaymentDueAt()
                : this.missedPaymentDueAt;
        return dueAt == null || !paidAt.isAfter(dueAt);
    }

    private static void validateBidPrice(Money bidPrice) {
        if (bidPrice == null || !bidPrice.isPositive()) {
            throw new InvalidBidPriceException();
        }
    }

    public boolean isActive() {
        return this.status == BidStatus.ACTIVE;
    }

    public boolean isPending() {
        return this.status == BidStatus.PENDING;
    }



    public void paid() {
        if (this.status != BidStatus.WINNING) {
            throw new IllegalStateException("낙찰 상태의 입찰만 결제 완료 처리할 수 있습니다");
        }
        this.status = BidStatus.PAYMENT_COMPLETED;
        this.updatedAt = LocalDateTime.now();
    }
}
