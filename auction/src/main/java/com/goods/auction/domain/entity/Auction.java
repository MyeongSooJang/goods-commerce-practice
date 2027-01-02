package com.goods.auction.domain.entity;

import com.goods.auction.common.exception.domain.AuctionNotCancelableException;
import com.goods.auction.common.exception.domain.AuctionNotOngoingException;
import com.goods.auction.common.exception.domain.AuctionNotPendingPaymentException;
import com.goods.auction.common.exception.domain.BidBelowStartPriceException;
import com.goods.auction.common.exception.domain.BidIncrementNotMetException;
import com.goods.auction.common.exception.domain.BidPriceUnitNotMetException;
import com.goods.auction.common.exception.domain.HighestBidderRebidNotAllowedException;
import com.goods.auction.common.exception.domain.NotAuctionSellerException;
import com.goods.auction.common.exception.domain.PendingBidExistsException;
import com.goods.auction.common.exception.domain.SelfBidNotAllowedException;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.model.Money;
import com.goods.auction.domain.model.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
//옥션
@Getter
@Entity
@Table(name = "auction")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Auction {

    private static final long EXTEND_THRESHOLD_SECONDS = 30L;
    private static final long EXTEND_AMOUNT_SECONDS = 10L;
    private static final long CLOSE_DELAY_WARNING_MINUTES = 1L;
    private static final long PAYMENT_PERIOD_HOURS = 24L;
    private static final long PAYMENT_EXPIRY_GRACE_MINUTES = 1L;
    private static final long PAYMENT_REMINDER_HOURS = 1L;
    private static final long CANCEL_DEADLINE_HOURS = 1L;
    private static final long PRODUCT_LOCK_HOURS = 1L;
    private static final Money MIN_PRICE_UNIT = new Money(500);

    @Id
    @Column(name = "auction_id", nullable = false, updatable = false)
    private UUID auctionId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "product_title", nullable = false)
    private String productTitle;

    @Column(name = "thumbnail_key", nullable = false)
    private String thumbnailKey;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "start_price", nullable = false)
    private Money startPrice;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "bid_unit", nullable = false)
    private Money bidUnit;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "current_highest_price")
    private Money currentHighestPrice;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "scheduled_close_at", nullable = false, updatable = false)
    private LocalDateTime scheduledCloseAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    @Column(name = "payment_due_at")
    private LocalDateTime paymentDueAt;

    @Column(name = "payment_reminded_at")
    private LocalDateTime paymentRemindedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private AuctionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private Auction(
            UUID auctionId,
            UUID productId,
            String productTitle,
            String thumbnailKey,
            UUID sellerId,
            Money startPrice,
            Money bidUnit,
            LocalDateTime startedAt,
            LocalDateTime scheduledCloseAt,
            LocalDateTime endedAt,
            AuctionStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.auctionId = Objects.requireNonNull(auctionId);
        this.productId = Objects.requireNonNull(productId);
        this.productTitle = Objects.requireNonNull(productTitle);
        this.thumbnailKey = Objects.requireNonNull(thumbnailKey);
        this.sellerId = Objects.requireNonNull(sellerId);
        this.startPrice = Objects.requireNonNull(startPrice);
        this.bidUnit = Objects.requireNonNull(bidUnit);
        this.startedAt = Objects.requireNonNull(startedAt);
        this.scheduledCloseAt = Objects.requireNonNull(scheduledCloseAt);
        this.endedAt = Objects.requireNonNull(endedAt);
        this.status = Objects.requireNonNull(status);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.currentHighestPrice = null;
    }

    public static Auction create(
            UUID productId,
            String productTitle,
            String thumbnailKey,
            UUID sellerId,
            Money startPrice,
            Money bidUnit,
            LocalDateTime startedAt,
            LocalDateTime scheduledCloseAt
    ) {
        validateStartPrice(startPrice);
        validateBidUnit(bidUnit);
        validateScheduledCloseAt(startedAt, scheduledCloseAt);

        LocalDateTime now = LocalDateTime.now();
        return new Auction(
                UUID.randomUUID(),
                productId,
                productTitle,
                thumbnailKey,
                sellerId,
                startPrice,
                bidUnit,
                startedAt,
                scheduledCloseAt,
                scheduledCloseAt,
                AuctionStatus.WAITING,
                now,
                now
        );
    }

    private static void validateBidUnit(Money bidUnit) {
        if (bidUnit == null || !bidUnit.isPositive()) {
            throw new IllegalArgumentException("최소 입찰 단위는 0보다 커야 합니다");
        }
        if (!bidUnit.isMultipleOf(MIN_PRICE_UNIT)) {
            throw new IllegalArgumentException("최소 입찰 단위는 500원 배수여야 합니다");
        }
    }

    private static void validateStartPrice(Money startPrice) {
        if (startPrice == null || !startPrice.isPositive()) {
            throw new IllegalArgumentException("시작가는 0보다 커야 합니다");
        }
        if (!startPrice.isMultipleOf(MIN_PRICE_UNIT)) {
            throw new IllegalArgumentException("시작가는 500원 배수여야 합니다");
        }
    }

    private static void validateScheduledCloseAt(LocalDateTime startedAt, LocalDateTime scheduledCloseAt) {
        if (startedAt == null || scheduledCloseAt == null) {
            throw new IllegalArgumentException("시작/종료 시각이 필요합니다");
        }
        if (!scheduledCloseAt.isAfter(startedAt)) {
            throw new IllegalArgumentException("종료 시각은 시작 시각 이후여야 합니다");
        }
    }

    public void start() {
        if (this.status != AuctionStatus.WAITING) {
            throw new IllegalStateException("대기 중인 경매만 시작할 수 있습니다");
        }
        this.status = AuctionStatus.ONGOING;
        this.updatedAt = LocalDateTime.now();
    }

    public void updateThumbnailKey(String newThumbnailKey) {
        this.thumbnailKey = newThumbnailKey == null ? "" : newThumbnailKey;
        this.updatedAt = LocalDateTime.now();
    }

    public void validatePendingBid(UUID bidderId,
                                   Money bidPrice,
                                   UUID currentHighestBidderId,
                                   boolean hasPendingBid,
                                   LocalDateTime now)
    {
        if (this.status != AuctionStatus.ONGOING || isEndedAt(now)) {
            throw new AuctionNotOngoingException();
        }
        if (this.sellerId.equals(bidderId)) {
            throw new SelfBidNotAllowedException();
        }
        if (currentHighestBidderId != null && currentHighestBidderId.equals(bidderId)) {
            throw new HighestBidderRebidNotAllowedException();
        }
        if (hasPendingBid) {
            throw new PendingBidExistsException();
        }
        if (!bidPrice.isMultipleOf(this.bidUnit)) {
            throw new BidPriceUnitNotMetException();
        }
        validateBidPriceIncrement(bidPrice);
    }

    public boolean isHigherThanCurrentBid(Money bidPrice) {
        if (this.currentHighestPrice == null) {
            return !bidPrice.isLessThan(this.startPrice);
        }
        return bidPrice.isGreaterThan(this.currentHighestPrice);
    }

    public void updateHighestPrice(Money bidPrice) {
        this.currentHighestPrice = bidPrice;
        this.updatedAt = LocalDateTime.now();
    }

    public void changeToPendingPayment(LocalDateTime wonAt) {
        if (this.status != AuctionStatus.ONGOING) {
            throw new IllegalStateException("진행 중인 경매만 결제 대기로 전환할 수 있습니다");
        }
        this.status = AuctionStatus.PENDING_PAYMENT;
        this.paymentDueAt = wonAt.plusHours(PAYMENT_PERIOD_HOURS);
        this.updatedAt = LocalDateTime.now();
    }

    public void passToRunnerUp(LocalDateTime passedAt) {
        validatePendingPayment();
        this.paymentDueAt = passedAt.plusHours(PAYMENT_PERIOD_HOURS);
        this.paymentRemindedAt = null;
        this.updatedAt = LocalDateTime.now();
    }

    public void validatePendingPayment() {
        if (this.status != AuctionStatus.PENDING_PAYMENT) {
            throw new AuctionNotPendingPaymentException();
        }
    }

    public static LocalDateTime latestExpiredPaymentDueAt(LocalDateTime now) {
        return now.minusMinutes(PAYMENT_EXPIRY_GRACE_MINUTES);
    }

    public static LocalDateTime latestRemindablePaymentDueAt(LocalDateTime now) {
        return now.plusHours(PAYMENT_REMINDER_HOURS);
    }

    public boolean isPaymentExpiredAt(LocalDateTime now) {
        return isAwaitingPaymentWithDue() && !this.paymentDueAt.isAfter(latestExpiredPaymentDueAt(now));
    }

    public boolean isPaymentReminderDueAt(LocalDateTime now) {
        return isAwaitingPaymentWithDue()
                && this.paymentRemindedAt == null
                && this.paymentDueAt.isAfter(now)
                && !this.paymentDueAt.isAfter(latestRemindablePaymentDueAt(now));
    }

    public void markPaymentReminded(LocalDateTime remindedAt) {
        this.paymentRemindedAt = remindedAt;
        this.updatedAt = LocalDateTime.now();
    }

    private boolean isAwaitingPaymentWithDue() {
        return this.status == AuctionStatus.PENDING_PAYMENT && this.paymentDueAt != null;
    }

    public boolean locksProductAt(LocalDateTime now) {
        if (this.status == AuctionStatus.WAITING) {
            return !now.isBefore(this.startedAt.minusHours(PRODUCT_LOCK_HOURS));
        }
        return !isClosedWithoutSale();
    }

    public boolean isClosedWithoutSale() {
        return isFailed() || this.status == AuctionStatus.CANCELED;
    }

    public boolean isFailed() {
        return this.status == AuctionStatus.FAILED;
    }

    public boolean isCompleted() {
        return this.status == AuctionStatus.COMPLETED;
    }

    public void cancel(UUID requesterId, LocalDateTime now) {
        if (!this.sellerId.equals(requesterId)) {
            throw new NotAuctionSellerException();
        }
        if (this.status != AuctionStatus.WAITING
                || now.isAfter(this.startedAt.minusHours(CANCEL_DEADLINE_HOURS))) {
            throw new AuctionNotCancelableException();
        }
        this.status = AuctionStatus.CANCELED;
        this.updatedAt = LocalDateTime.now();
    }

    public void changeToFailed() {
        if (this.status != AuctionStatus.ONGOING && this.status != AuctionStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("진행 중이거나 결제 대기 상태의 경매만 유찰 처리할 수 있습니다");
        }
        this.status = AuctionStatus.FAILED;
        this.updatedAt = LocalDateTime.now();
    }

    public void complete() {
        if (this.status != AuctionStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("결제 대기 상태의 경매만 낙찰 확정할 수 있습니다");
        }
        this.status = AuctionStatus.COMPLETED;
        this.updatedAt = LocalDateTime.now();
    }

    private void validateBidPriceIncrement(Money bidPrice) {
        if (this.currentHighestPrice == null) {
            if (bidPrice.isLessThan(this.startPrice)) {
                throw new BidBelowStartPriceException();
            }
        } else {
            if (bidPrice.isLessThan(this.currentHighestPrice.plus(this.bidUnit))) {
                throw new BidIncrementNotMetException();
            }
        }
    }

    public void extendForConfirmedBid(LocalDateTime receivedAt, LocalDateTime confirmedAt) {
        if (isEndedAt(confirmedAt)) {
            this.endedAt = confirmedAt.plusSeconds(EXTEND_AMOUNT_SECONDS);
            return;
        }
        if (isNearEndAt(receivedAt)) {
            this.endedAt = this.endedAt.plusSeconds(EXTEND_AMOUNT_SECONDS);
        }
    }

    public boolean isClosableAt(LocalDateTime now) {
        return this.status == AuctionStatus.ONGOING && isEndedAt(now);
    }

    public boolean isCloseDelayedAt(LocalDateTime now) {
        return now.isAfter(this.endedAt.plusMinutes(CLOSE_DELAY_WARNING_MINUTES));
    }

    private boolean isEndedAt(LocalDateTime now) {
        return !now.isBefore(this.endedAt);
    }

    private boolean isNearEndAt(LocalDateTime receivedAt) {
        return !receivedAt.isBefore(this.endedAt.minusSeconds(EXTEND_THRESHOLD_SECONDS));
    }
}
