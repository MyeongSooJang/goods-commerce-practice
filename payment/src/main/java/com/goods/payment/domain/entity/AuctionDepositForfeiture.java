package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.AuctionDepositForfeitureReason;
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
@Table(name = "auction_deposit_forfeiture", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuctionDepositForfeiture extends AssignedIdEntity {

    @Id
    @Column(name = "auction_deposit_forfeiture_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "auction_deposit_id", nullable = false, updatable = false)
    private UUID auctionDepositId;

    @Column(name = "bid_id", nullable = false, updatable = false)
    private UUID bidId;

    @Column(name = "auction_id", nullable = false, updatable = false)
    private UUID auctionId;

    @Column(name = "bidder_id", nullable = false, updatable = false)
    private UUID bidderId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "forfeited_amount", nullable = false, updatable = false)
    private Money forfeitedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, updatable = false, length = 30)
    private AuctionDepositForfeitureReason reason;

    @Column(name = "forfeited_at", nullable = false, updatable = false)
    private LocalDateTime forfeitedAt;

    @Column(name = "returned_at")
    private LocalDateTime returnedAt;

    private AuctionDepositForfeiture(UUID id,
                                     AuctionDeposit deposit,
                                     AuctionDepositForfeitureReason reason,
                                     LocalDateTime forfeitedAt)
    {
        this.id = Objects.requireNonNull(id);
        this.auctionDepositId = deposit.getId();
        this.bidId = deposit.getBidId();
        this.auctionId = deposit.getAuctionId();
        this.bidderId = deposit.getBidderId();
        this.forfeitedAmount = deposit.getDepositAmount();
        this.reason = Objects.requireNonNull(reason);
        this.forfeitedAt = Objects.requireNonNull(forfeitedAt);
    }

    static AuctionDepositForfeiture create(UUID id,
                                           AuctionDeposit deposit,
                                           AuctionDepositForfeitureReason reason,
                                           LocalDateTime forfeitedAt)
    {
        return new AuctionDepositForfeiture(id,
                                            deposit,
                                            reason,
                                            forfeitedAt);
    }

    public void recordReturn(LocalDateTime returnedAt) {
        validateNotReturned();
        this.returnedAt = Objects.requireNonNull(returnedAt);
    }

    private void validateNotReturned() {
        if (returnedAt != null) {
            throw new IllegalStateException("이미 반환한 몰수 내역입니다.");
        }
    }
}
