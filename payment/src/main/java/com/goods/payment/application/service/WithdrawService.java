package com.goods.payment.application.service;

import com.goods.payment.application.dto.WithdrawCommand;
import com.goods.payment.application.dto.WithdrawListItemResult;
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

        saveWithdrawal(wallet, walletTransaction, withdrawRequest);
        return convertWithdrawResult(withdrawRequest, wallet);
    }

    private ProtectedBankAccount encryptAccount(BankAccount bankAccount) {
        return withdrawAccountProtectionPort.protect(bankAccount);
    }

    /**
     * 관리자가 계좌로 송금을 마친 출금 요청을 완료 처리한다.
     */
    public WithdrawListItemResult completeWithdrawal(UUID withdrawRequestId) {
        WithdrawRequest withdrawRequest = findWithdrawRequestForUpdate(withdrawRequestId);

        withdrawRequest.complete(timeProvider.now());
        withdrawRequestRepository.save(withdrawRequest);

        return new WithdrawListItemResult(withdrawRequest);
    }

    /**
     * 송금에 실패한 출금 요청을 실패 처리하고, 지갑에서 빠져나간 출금액을 되돌린다.
     */
    public WithdrawListItemResult failWithdrawal(UUID withdrawRequestId, String failureReason) {
        WithdrawRequest withdrawRequest = findWithdrawRequestForUpdate(withdrawRequestId);
        LocalDateTime now = timeProvider.now();

        withdrawRequest.fail(failureReason, now);
        Wallet wallet = findWalletForUpdate(withdrawRequest.getMemberId());
        WalletTransaction refundTransaction = wallet.refundWithdrawal(idGenerator.generateUuid(),
                                                                        withdrawRequest,
                                                                        now);

        withdrawRequestRepository.save(withdrawRequest);
        walletRepository.save(wallet);
        walletTransactionRepository.save(refundTransaction);
        return new WithdrawListItemResult(withdrawRequest);
    }

    @Transactional(readOnly = true)
    public BankAccount findTransferAccount(UUID withdrawRequestId) {
        WithdrawRequest withdrawRequest = withdrawRequestRepository.findById(withdrawRequestId)
                .orElseThrow(WithdrawRequestNotFoundException::new);

        ProtectedBankAccount protectedAccount = withdrawRequest.findTransferAccount();
        return withdrawAccountProtectionPort.reveal(protectedAccount);
    }

    private void saveWithdrawal(Wallet wallet, WalletTransaction walletTransaction, WithdrawRequest withdrawRequest) {
        walletRepository.save(wallet);
        walletTransactionRepository.save(walletTransaction);
        withdrawRequestRepository.save(withdrawRequest);
    }

    private Wallet findWalletForUpdate(UUID memberId) {
        return walletRepository.findByMemberIdForUpdate(memberId)
                .orElseThrow(WalletNotFoundException::new);
    }

    private WithdrawRequest findWithdrawRequestForUpdate(UUID withdrawRequestId) {
        return withdrawRequestRepository.findByIdForUpdate(withdrawRequestId)
                .orElseThrow(WithdrawRequestNotFoundException::new);
    }

    private WithdrawResult convertWithdrawResult(WithdrawRequest withdrawRequest, Wallet wallet) {
        return new WithdrawResult(withdrawRequest.getId(),
                                  withdrawRequest.getAmount().amount(),
                                  withdrawRequest.getFee().amount(),
                                  withdrawRequest.getActualAmount().amount(),
                                  withdrawRequest.getMaskedBankAccount(),
                                  withdrawRequest.getStatus(),
                                  wallet.getBalance().amount(),
                                  withdrawRequest.getRequestedAt(),
                                  withdrawRequest.getProcessedAt());
    }
}
