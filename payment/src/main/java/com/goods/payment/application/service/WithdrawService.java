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
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.application.port.WithdrawAccountProtectionPort;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WithdrawService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final WithdrawRequestRepository withdrawRequestRepository;
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;
    private final WithdrawAccountProtectionPort withdrawAccountProtectionPort;

    public WithdrawService(
            WalletRepository walletRepository,
            WalletTransactionRepository walletTransactionRepository,
            WithdrawRequestRepository withdrawRequestRepository,
            IdentifierGenerator identifierGenerator,
            TimeProvider timeProvider,
            WithdrawAccountProtectionPort withdrawAccountProtectionPort
    ) {
        this.walletRepository = walletRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.withdrawRequestRepository = withdrawRequestRepository;
        this.identifierGenerator = identifierGenerator;
        this.timeProvider = timeProvider;
        this.withdrawAccountProtectionPort = withdrawAccountProtectionPort;
    }

    public WithdrawResult withdraw(WithdrawCommand command) {
        Money amount = new Money(command.amount());
        BankAccount bankAccount = new BankAccount(command.bankAccount(), command.accountHolder());
        Wallet wallet = findWalletForUpdate(command.memberId());
        LocalDateTime now = timeProvider.now();

        WithdrawRequest withdrawRequest = WithdrawRequest.create(identifierGenerator.generateUuid(),
                                                                 command.memberId(),
                                                                 wallet.getId(),
                                                                 amount,
                                                                 protectBankAccount(bankAccount),
                                                                 now);

        WalletTransaction walletTransaction = wallet.withdraw(identifierGenerator.generateUuid(),
                                                              withdrawRequest.getAmount(),
                                                              withdrawRequest.getWithdrawRequestId(),
                                                              now);

        withdrawRequest.startProcessing(walletTransaction.getId(), now);
        saveWithdrawal(wallet, walletTransaction, withdrawRequest);
        return toWithdrawResult(withdrawRequest, wallet);
    }

    /**
     * 관리자가 계좌로 송금을 마친 출금 요청을 완료 처리한다.
     */
    public WithdrawListItemResult completeWithdrawal(UUID withdrawRequestId) {
        WithdrawRequest withdrawRequest = findWithdrawRequestForUpdate(withdrawRequestId);

        withdrawRequest.complete(timeProvider.now());
        withdrawRequestRepository.save(withdrawRequest);

        return toWithdrawListItemResult(withdrawRequest);
    }

    /**
     * 송금에 실패한 출금 요청을 실패 처리하고, 지갑에서 빠져나간 출금액을 되돌린다.
     */
    public WithdrawListItemResult failWithdrawal(UUID withdrawRequestId, String failureReason) {
        WithdrawRequest withdrawRequest = findWithdrawRequestForUpdate(withdrawRequestId);
        LocalDateTime now = timeProvider.now();

        withdrawRequest.fail(failureReason, now);
        Wallet wallet = findWalletForUpdate(withdrawRequest.getMemberId());
        WalletTransaction refundTransaction = wallet.refundWithdrawal(identifierGenerator.generateUuid(),
                                                                      withdrawRequest.getAmount(),
                                                                      withdrawRequest.getWithdrawRequestId(),
                                                                      now);

        withdrawRequestRepository.save(withdrawRequest);
        walletRepository.save(wallet);
        walletTransactionRepository.save(refundTransaction);
        return toWithdrawListItemResult(withdrawRequest);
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

    private ProtectedBankAccount protectBankAccount(BankAccount bankAccount) {
        return new ProtectedBankAccount(withdrawAccountProtectionPort.encrypt(bankAccount.number()),
                                        withdrawAccountProtectionPort.encrypt(bankAccount.holder()),
                                        withdrawAccountProtectionPort.mask(bankAccount.number()));
    }

    private WithdrawResult toWithdrawResult(WithdrawRequest withdrawRequest, Wallet wallet) {
        return new WithdrawResult(withdrawRequest.getWithdrawRequestId(),
                                  withdrawRequest.getAmount().amount(),
                                  withdrawRequest.getFee().amount(),
                                  withdrawRequest.getActualAmount().amount(),
                                  withdrawRequest.getMaskedBankAccount(),
                                  withdrawRequest.getStatus(),
                                  wallet.getBalance().amount(),
                                  withdrawRequest.getRequestedAt(),
                                  withdrawRequest.getProcessedAt());
    }

    private WithdrawListItemResult toWithdrawListItemResult(WithdrawRequest withdrawRequest) {
        return new WithdrawListItemResult(withdrawRequest.getWithdrawRequestId(),
                                          withdrawRequest.getAmount().amount(),
                                          withdrawRequest.getFee().amount(),
                                          withdrawRequest.getActualAmount().amount(),
                                          withdrawRequest.getMaskedBankAccount(),
                                          withdrawRequest.getStatus(),
                                          withdrawRequest.getRequestedAt(),
                                          withdrawRequest.getProcessedAt());
    }
}
