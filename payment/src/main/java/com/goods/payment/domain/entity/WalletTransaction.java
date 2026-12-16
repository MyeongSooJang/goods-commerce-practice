package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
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
@Table(name = "wallet_transaction", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletTransaction extends AssignedIdEntity {

    @Id
    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(name = "amount", nullable = false)
    private long amount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "balance_after", nullable = false)
    private Money balanceAfter;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false)
    private WalletTransactionType transactionType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type")
    private WalletTransactionReferenceType referenceType;

    @Column(name = "description")
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private WalletTransaction(UUID id,
                              UUID walletId,
                              long amount,
                              Money balanceAfter,
                              WalletTransactionType transactionType,
                              UUID referenceId,
                              WalletTransactionReferenceType referenceType,
                              String description,
                              LocalDateTime createdAt)
    {
        this.id = Objects.requireNonNull(id);
        this.walletId = Objects.requireNonNull(walletId);
        this.amount = amount;
        this.balanceAfter = Objects.requireNonNull(balanceAfter);
        this.transactionType = Objects.requireNonNull(transactionType);
        this.referenceId = referenceId;
        this.referenceType = referenceType;
        this.description = description;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    static WalletTransaction charge(UUID transactionId,
                                    UUID walletId,
                                    Money amount,
                                    Money balanceAfter,
                                    UUID chargeId,
                                    LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.CHARGE,
                      WalletTransactionReferenceType.CHARGE,
                      amount,
                      balanceAfter,
                      chargeId,
                      createdAt);
    }

    static WalletTransaction refund(UUID transactionId,
                                    UUID walletId,
                                    Money amount,
                                    Money balanceAfter,
                                    UUID refundId,
                                    LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.REFUND,
                      WalletTransactionReferenceType.REFUND,
                      amount,
                      balanceAfter,
                      refundId,
                      createdAt);
    }

    static WalletTransaction returnAuctionDeposit(UUID transactionId,
                                                  UUID walletId,
                                                  Money amount,
                                                  Money balanceAfter,
                                                  UUID auctionId,
                                                  LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.AUCTION_DEPOSIT_REFUND,
                      WalletTransactionReferenceType.AUCTION_BID,
                      amount,
                      balanceAfter,
                      auctionId,
                      createdAt);
    }

    static WalletTransaction settle(UUID transactionId,
                                    UUID walletId,
                                    Money amount,
                                    Money balanceAfter,
                                    UUID settlementId,
                                    WalletTransactionReferenceType settlementType,
                                    LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.SETTLEMENT,
                      settlementType,
                      amount,
                      balanceAfter,
                      settlementId,
                      createdAt);
    }

    static WalletTransaction purchase(UUID transactionId,
                                      UUID walletId,
                                      Money amount,
                                      Money balanceAfter,
                                      UUID orderId,
                                      LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.PURCHASE,
                      WalletTransactionReferenceType.ORDER,
                      amount,
                      balanceAfter,
                      orderId,
                      createdAt);
    }

    static WalletTransaction holdAuctionDeposit(UUID transactionId,
                                                UUID walletId,
                                                Money amount,
                                                Money balanceAfter,
                                                UUID auctionId,
                                                LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.AUCTION_DEPOSIT_HOLD,
                      WalletTransactionReferenceType.AUCTION_BID,
                      amount,
                      balanceAfter,
                      auctionId,
                      createdAt);
    }

    static WalletTransaction withdraw(UUID transactionId,
                                      UUID walletId,
                                      Money amount,
                                      Money balanceAfter,
                                      UUID withdrawRequestId,
                                      LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.WITHDRAWAL,
                      WalletTransactionReferenceType.WITHDRAW_REQUEST,
                      amount,
                      balanceAfter,
                      withdrawRequestId,
                      createdAt);
    }

    static WalletTransaction refundWithdrawal(UUID transactionId,
                                              UUID walletId,
                                              Money amount,
                                              Money balanceAfter,
                                              UUID withdrawRequestId,
                                              LocalDateTime createdAt)
    {
        return create(transactionId,
                      walletId,
                      WalletTransactionType.WITHDRAWAL_REFUND,
                      WalletTransactionReferenceType.WITHDRAW_REQUEST,
                      amount,
                      balanceAfter,
                      withdrawRequestId,
                      createdAt);
    }

    private static WalletTransaction create(UUID transactionId,
                                            UUID walletId,
                                            WalletTransactionType transactionType,
                                            WalletTransactionReferenceType referenceType,
                                            Money amount,
                                            Money balanceAfter,
                                            UUID referenceId,
                                            LocalDateTime createdAt)
    {
        long signedAmount = transactionType.increasesBalance() ? amount.amount() : -amount.amount();
        return new WalletTransaction(transactionId,
                                     walletId,
                                     signedAmount,
                                     balanceAfter,
                                     transactionType,
                                     referenceId,
                                     referenceType,
                                     transactionType.description(),
                                     createdAt);
    }
}
