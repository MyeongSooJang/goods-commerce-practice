package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.WithdrawStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.MoneyConverter;
import com.goods.payment.domain.model.WithdrawPolicy;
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
@Table(name = "withdraw_request", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WithdrawRequest {

    @Id
    @Column(name = "withdraw_request_id", nullable = false, updatable = false)
    private UUID withdrawRequestId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID walletId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "amount", nullable = false)
    private Money amount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "fee", nullable = false)
    private Money fee;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "actual_amount", nullable = false)
    private Money actualAmount;

    @Column(name = "encrypted_bank_account", nullable = false)
    private String encryptedBankAccount;

    @Column(name = "encrypted_account_holder", nullable = false)
    private String encryptedAccountHolder;

    @Column(name = "masked_bank_account", nullable = false)
    private String maskedBankAccount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private WithdrawStatus status;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "wallet_transaction_id")
    private UUID walletTransactionId;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private WithdrawRequest(
            UUID withdrawRequestId,
            UUID memberId,
            UUID walletId,
            Money amount,
            Money fee,
            Money actualAmount,
            String encryptedBankAccount,
            String encryptedAccountHolder,
            String maskedBankAccount,
            WithdrawStatus status,
            String failureReason,
            UUID walletTransactionId,
            LocalDateTime requestedAt,
            LocalDateTime processedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.withdrawRequestId = Objects.requireNonNull(withdrawRequestId);
        this.memberId = Objects.requireNonNull(memberId);
        this.walletId = Objects.requireNonNull(walletId);
        this.amount = Objects.requireNonNull(amount);
        this.fee = Objects.requireNonNull(fee);
        this.actualAmount = Objects.requireNonNull(actualAmount);
        this.encryptedBankAccount = Objects.requireNonNull(encryptedBankAccount);
        this.encryptedAccountHolder = Objects.requireNonNull(encryptedAccountHolder);
        this.maskedBankAccount = Objects.requireNonNull(maskedBankAccount);
        this.status = Objects.requireNonNull(status);
        this.failureReason = failureReason;
        this.walletTransactionId = walletTransactionId;
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.processedAt = processedAt;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static WithdrawRequest request(UUID withdrawRequestId,
                                          UUID memberId,
                                          UUID walletId,
                                          Money amount,
                                          String encryptedBankAccount,
                                          String encryptedAccountHolder,
                                          String maskedBankAccount,
                                          LocalDateTime requestedAt)
    {
        WithdrawPolicy.validateAmount(amount);
        Money fee = WithdrawPolicy.calculateFee(amount);
        Money actualAmount = amount.minus(fee);
        return new WithdrawRequest(withdrawRequestId,
                                   memberId,
                                   walletId,
                                   amount,
                                   fee,
                                   actualAmount,
                                   encryptedBankAccount,
                                   encryptedAccountHolder,
                                   maskedBankAccount,
                                   WithdrawStatus.REQUESTED,
                                   null,
                                   null,
                                   requestedAt,
                                   null,
                                   requestedAt,
                                   requestedAt);
    }

    public void startProcessing(UUID walletTransactionId, LocalDateTime processingAt) {
        validateStatus(WithdrawStatus.REQUESTED);
        this.walletTransactionId = Objects.requireNonNull(walletTransactionId);
        this.status = WithdrawStatus.PROCESSING;
        this.updatedAt = Objects.requireNonNull(processingAt);
    }

    public void complete(LocalDateTime processedAt) {
        validateStatus(WithdrawStatus.PROCESSING);
        this.status = WithdrawStatus.COMPLETED;
        this.processedAt = Objects.requireNonNull(processedAt);
        this.updatedAt = processedAt;
    }

    public void fail(String failureReason, LocalDateTime failedAt) {
        validateStatus(WithdrawStatus.PROCESSING);
        validateFailureReason(failureReason);
        this.status = WithdrawStatus.FAILED;
        this.failureReason = failureReason;
        this.processedAt = Objects.requireNonNull(failedAt);
        this.updatedAt = failedAt;
    }

    private void validateFailureReason(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            throw new IllegalArgumentException("출금 실패 사유는 필수입니다.");
        }
    }

    private void validateStatus(WithdrawStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("출금 요청 상태가 " + expected + "가 아니라 변경할 수 없습니다. 현재 상태: " + status);
        }
    }
}
