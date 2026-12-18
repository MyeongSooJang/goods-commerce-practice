package com.goods.payment.application.service;

import com.goods.payment.application.dto.WithdrawCommand;
import com.goods.payment.application.dto.WithdrawRequestResult;
import com.goods.payment.application.dto.WithdrawResult;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.common.exception.WithdrawRequestNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.model.BankAccount;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.ProtectedBankAccount;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.repository.WithdrawRequestRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.application.port.WithdrawAccountProtectionPort;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class WithdrawService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final WithdrawRequestRepository withdrawRequestRepository;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;
    private final WithdrawAccountProtectionPort withdrawAccountProtectionPort;

    public WithdrawResult withdraw(UUID memberId, WithdrawCommand command) {
        LocalDateTime now = timeProvider.now();
        Money amount = new Money(command.amount());
        BankAccount bankAccount = new BankAccount(command.bankCode(),
                                                  command.bankAccount(),
                                                  command.accountHolder());

        ProtectedBankAccount protectedAccount = encryptAccount(bankAccount);
        WithdrawRequest withdrawRequest = WithdrawRequest.create(idGenerator.generateUuid(),
                                                                 memberId,
                                                                 amount,
                                                                 protectedAccount,
                                                                 now);
        Wallet wallet = findWalletForUpdate(memberId);
        WalletTransaction walletTransaction = wallet.withdraw(idGenerator.generateUuid(),
                                                              withdrawRequest,
                                                              now);

        saveWithdrawRecords(wallet, walletTransaction, withdrawRequest);

        return new WithdrawResult(withdrawRequest, wallet);
    }

    public WithdrawRequestResult completeWithdrawal(UUID withdrawRequestId) {
        WithdrawRequest withdrawRequest = findWithdrawRequestForUpdate(withdrawRequestId);
        withdrawRequest.complete(timeProvider.now());
        withdrawRequestRepository.save(withdrawRequest);

        return new WithdrawRequestResult(withdrawRequest);
    }

    public WithdrawRequestResult failWithdrawal(UUID withdrawRequestId, String failureReason) {
        WithdrawRequest withdrawRequest = findWithdrawRequestForUpdate(withdrawRequestId);
        LocalDateTime now = timeProvider.now();
        withdrawRequest.fail(failureReason, now);

        Wallet wallet = findWalletForUpdate(withdrawRequest.getMemberId());
        WalletTransaction walletTransaction = wallet.refundWithdrawal(idGenerator.generateUuid(),
                                                                      withdrawRequest,
                                                                      now);

        saveWithdrawRecords(wallet, walletTransaction, withdrawRequest);

        return new WithdrawRequestResult(withdrawRequest);
    }

    @Transactional(readOnly = true)
    public BankAccount findTransferAccount(UUID withdrawRequestId) {
        WithdrawRequest withdrawRequest = findWithdrawRequest(withdrawRequestId);
        ProtectedBankAccount protectedAccount = withdrawRequest.findProtectedTransferAccount();
        return withdrawAccountProtectionPort.reveal(protectedAccount);
    }

    private void saveWithdrawRecords(Wallet wallet, WalletTransaction walletTransaction, WithdrawRequest withdrawRequest) {
        walletRepository.save(wallet);
        walletTransactionRepository.save(walletTransaction);
        withdrawRequestRepository.save(withdrawRequest);
    }

    private Wallet findWalletForUpdate(UUID memberId) {
        return walletRepository.findByMemberIdForUpdate(memberId)
                .orElseThrow(WalletNotFoundException::new);
    }

    private WithdrawRequest findWithdrawRequest(UUID withdrawRequestId) {
        return withdrawRequestRepository.findById(withdrawRequestId)
                .orElseThrow(WithdrawRequestNotFoundException::new);
    }

    private WithdrawRequest findWithdrawRequestForUpdate(UUID withdrawRequestId) {
        return withdrawRequestRepository.findByIdForUpdate(withdrawRequestId)
                .orElseThrow(WithdrawRequestNotFoundException::new);
    }

    private ProtectedBankAccount encryptAccount(BankAccount bankAccount) {
        return withdrawAccountProtectionPort.protect(bankAccount);
    }
}
