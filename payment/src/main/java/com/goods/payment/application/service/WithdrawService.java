package com.goods.payment.application.service;

import com.goods.payment.application.dto.WithdrawCommand;
import com.goods.payment.application.dto.WithdrawResult;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.common.exception.InvalidWithdrawAccountException;
import com.goods.payment.common.exception.InvalidWithdrawRequestException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.repository.WithdrawRequestRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.application.port.WithdrawAccountProtectionPort;
import java.time.LocalDateTime;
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
        validateCommand(command);

        Wallet wallet = walletRepository.findByMemberIdForUpdate(command.memberId())
                .orElseThrow(WalletNotFoundException::new);
        Money amount = new Money(command.amount());

        LocalDateTime now = timeProvider.now();
        String normalizedBankAccount = normalizeBankAccount(command.bankAccount());
        String normalizedAccountHolder = normalizeAccountHolder(command.accountHolder());

        WithdrawRequest withdrawRequest = WithdrawRequest.request(identifierGenerator.generateUuid(),
                                                                  command.memberId(),
                                                                  wallet.getId(),
                                                                  amount,
                                                                  withdrawAccountProtectionPort.encrypt(normalizedBankAccount),
                                                                  withdrawAccountProtectionPort.encrypt(normalizedAccountHolder),
                                                                  withdrawAccountProtectionPort.mask(normalizedBankAccount),
                                                                  now);
        validateSufficientBalance(wallet, withdrawRequest.getAmount());
        withdrawRequestRepository.save(withdrawRequest);

        WalletTransaction walletTransaction = wallet.withdraw(identifierGenerator.generateUuid(),
                                                              withdrawRequest.getAmount(),
                                                              withdrawRequest.getWithdrawRequestId(),
                                                              now);
        walletRepository.save(wallet);
        walletTransactionRepository.save(walletTransaction);

        withdrawRequest.awaitTransfer(walletTransaction.getId(), now);
        withdrawRequestRepository.save(withdrawRequest);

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

    private void validateCommand(WithdrawCommand command) {
        if (command.memberId() == null) {
            throw new InvalidWithdrawRequestException("회원 정보가 없어 출금 요청을 처리할 수 없습니다.");
        }
        if (command.amount() <= 0) {
            throw new InvalidWithdrawRequestException("출금 금액은 0보다 커야 합니다.");
        }
        if (command.bankAccount() == null || command.bankAccount().isBlank()) {
            throw new InvalidWithdrawAccountException("출금 계좌번호는 필수입니다.");
        }
        if (command.accountHolder() == null || command.accountHolder().isBlank()) {
            throw new InvalidWithdrawAccountException("예금주는 필수입니다.");
        }
    }

    private void validateSufficientBalance(Wallet wallet, Money amount) {
        if (!wallet.getBalance().isEnough(amount)) {
            throw new InsufficientWalletBalanceException();
        }
    }

    private String normalizeBankAccount(String bankAccount) {
        String normalized = bankAccount.trim().replace("-", "").replace(" ", "");
        if (!normalized.matches("\\d{6,20}")) {
            throw new InvalidWithdrawAccountException("출금 계좌번호는 숫자만 입력할 수 있으며 6자 이상 20자 이하여야 합니다.");
        }
        return normalized;
    }

    private String normalizeAccountHolder(String accountHolder) {
        String normalized = accountHolder.trim();
        if (normalized.isEmpty()) {
            throw new InvalidWithdrawAccountException("예금주는 공백일 수 없습니다.");
        }
        return normalized;
    }
}
