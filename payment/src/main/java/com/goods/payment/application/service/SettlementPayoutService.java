package com.goods.payment.application.service;

import com.goods.payment.application.dto.CreateWalletCommand;
import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class SettlementPayoutService {

    private final WalletCreateService walletCreateService;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final PaymentEventPort paymentEventPort;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;

    public void deposit(SettlementDepositCommand command) {
        if (isAlreadyPaid(command)) {
            return;
        }
        LocalDateTime now = timeProvider.now();
        Wallet sellerWallet = walletCreateService.findOrCreateWallet(
                new CreateWalletCommand(command.sellerMemberId(), now));
        WalletTransaction settlementTransaction = sellerWallet.depositSettlement(idGenerator.generateUuid(),
                                                                                 new Money(command.payoutAmount()),
                                                                                 command.settlementId(),
                                                                                 now);
        walletRepository.save(sellerWallet);
        walletTransactionRepository.save(settlementTransaction);
    }

    public void payout(SettlementPayoutCommand command) {
        deposit(new SettlementDepositCommand(command.settlementId(), command.sellerMemberId(), command.payoutAmount()));
        paymentEventPort.announceSettlementPayoutSucceeded(command, timeProvider.now());
    }

    private boolean isAlreadyPaid(SettlementDepositCommand command) {
        return walletTransactionRepository.existsByReferenceIdAndReferenceTypeIn(
                command.settlementId(),
                WalletTransactionReferenceType.settlementTypes());
    }
}
