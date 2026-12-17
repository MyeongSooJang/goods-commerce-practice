package com.goods.payment.domain.entity;

import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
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
@Table(name = "wallet", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Wallet extends AssignedIdEntity {

    @Id
    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false, unique = true)
    private UUID memberId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "balance", nullable = false)
    private Money balance;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private Wallet(UUID id, UUID memberId, LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.memberId = Objects.requireNonNull(memberId);
        this.balance = Money.ZERO;
        this.updatedAt = Objects.requireNonNull(createdAt);
        this.createdAt = createdAt;
    }

    public static Wallet create(UUID walletId, UUID memberId, LocalDateTime createdAt) {
        return new Wallet(walletId, memberId, createdAt);
    }

    public WalletTransaction charge(UUID transactionId,
                                    Money amount,
                                    UUID chargeId,
                                    LocalDateTime chargedAt)
    {
        increaseBalance(amount, chargedAt);
        return WalletTransaction.charge(transactionId,
                                        id,
                                        amount,
                                        balance,
                                        chargeId,
                                        chargedAt);
    }

    public WalletTransaction receiveRefund(UUID transactionId,
                                           Money amount,
                                           UUID refundId,
                                           LocalDateTime refundedAt)
    {
        increaseBalance(amount, refundedAt);
        return WalletTransaction.refund(transactionId,
                                        id,
                                        amount,
                                        balance,
                                        refundId,
                                        refundedAt);
    }

    public WalletTransaction returnAuctionDeposit(UUID transactionId,
                                                  Money amount,
                                                  UUID auctionId,
                                                  LocalDateTime returnedAt)
    {
        increaseBalance(amount, returnedAt);
        return WalletTransaction.returnAuctionDeposit(transactionId,
                                                      id,
                                                      amount,
                                                      balance,
                                                      auctionId,
                                                      returnedAt);
    }

    public WalletTransaction receiveSettlement(UUID transactionId,
                                               Money amount,
                                               UUID settlementId,
                                               WalletTransactionReferenceType settlementType,
                                               LocalDateTime paidAt)
    {
        increaseBalance(amount, paidAt);
        return WalletTransaction.settle(transactionId,
                                        id,
                                        amount,
                                        balance,
                                        settlementId,
                                        settlementType,
                                        paidAt);
    }

    public WalletTransaction payOrder(UUID transactionId,
                                      Money amount,
                                      UUID orderId,
                                      LocalDateTime paidAt)
    {
        decreaseBalance(amount, paidAt);
        return WalletTransaction.purchase(transactionId,
                                          id,
                                          amount,
                                          balance,
                                          orderId,
                                          paidAt);
    }

    public WalletTransaction holdAuctionDeposit(UUID transactionId,
                                                Money amount,
                                                UUID auctionId,
                                                LocalDateTime heldAt)
    {
        decreaseBalance(amount, heldAt);
        return WalletTransaction.holdAuctionDeposit(transactionId,
                                                    id,
                                                    amount,
                                                    balance,
                                                    auctionId,
                                                    heldAt);
    }

    public WalletTransaction withdraw(UUID transactionId,
                                      WithdrawRequest withdrawRequest,
                                      LocalDateTime withdrawnAt)
    {
        validateRequester(withdrawRequest);
        decreaseBalance(withdrawRequest.getAmount(), withdrawnAt);
        return WalletTransaction.withdraw(transactionId,
                                          id,
                                          withdrawRequest.getAmount(),
                                          balance,
                                          withdrawRequest.getId(),
                                          withdrawnAt);
    }

    public WalletTransaction refundWithdrawal(UUID transactionId,
                                              WithdrawRequest withdrawRequest,
                                              LocalDateTime refundedAt)
    {
        withdrawRequest.validateRefundable();
        validateRequester(withdrawRequest);
        increaseBalance(withdrawRequest.getAmount(), refundedAt);
        return WalletTransaction.refundWithdrawal(transactionId,
                                                  id,
                                                  withdrawRequest.getAmount(),
                                                  balance,
                                                  withdrawRequest.getId(),
                                                  refundedAt);
    }

    public boolean canCover(Money amount, Money pendingRefund) {
        return balance.plus(pendingRefund).isEnough(amount);
    }

    public boolean isOwnedBy(UUID memberId) {
        return this.memberId.equals(memberId);
    }

    private void validateRequester(WithdrawRequest withdrawRequest) {
        if (!isOwnedBy(withdrawRequest.getMemberId())) {
            throw new IllegalArgumentException("출금 요청자의 지갑이 아닙니다.");
        }
    }

    private void increaseBalance(Money amount, LocalDateTime occurredAt) {
        validatePositive(amount);
        this.balance = balance.plus(amount);
        this.updatedAt = Objects.requireNonNull(occurredAt);
    }

    private void decreaseBalance(Money amount, LocalDateTime occurredAt) {
        validatePositive(amount);
        validateSufficientBalance(amount);
        this.balance = balance.minus(amount);
        this.updatedAt = Objects.requireNonNull(occurredAt);
    }

    private void validatePositive(Money amount) {
        if (!Objects.requireNonNull(amount).isPositive()) {
            throw new IllegalArgumentException("금액은 0보다 커야 합니다.");
        }
    }

    private void validateSufficientBalance(Money amount) {
        if (!balance.isEnough(amount)) {
            throw new InsufficientWalletBalanceException();
        }
    }
}
