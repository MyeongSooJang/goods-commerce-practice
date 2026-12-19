package com.goods.payment.application.service;

import com.goods.payment.application.dto.SettlementDepositCommand;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class SettlementPayoutService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final PaymentEventPort paymentEventPort;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;

    public void deposit(SettlementDepositCommand command) {
        LocalDateTime now = timeProvider.now();
        Wallet newWallet = Wallet.create(idGenerator.generateUuid(), command.sellerMemberId(), now);
        Wallet sellerWallet = walletRepository.findOrCreateForUpdate(newWallet);
        if (isAlreadyDeposited(command)) {
            log.info("[SettlementAlreadyDeposited] settlementId={}", command.settlementId());
            return;
        }
        WalletTransaction settlementTransaction = sellerWallet.depositSettlement(idGenerator.generateUuid(),
                                                                                 new Money(command.payoutAmount()),
                                                                                 command.settlementId(),
                                                                                 now);
        walletRepository.save(sellerWallet);
        walletTransactionRepository.save(settlementTransaction);
        paymentEventPort.announceSettlementPayoutSucceeded(command, now);
    }

    private boolean isAlreadyDeposited(SettlementDepositCommand command) {
        return walletTransactionRepository.existsByReferenceIdAndReferenceType(
                command.settlementId(),
                WalletTransactionReferenceType.SETTLEMENT);
    }
}
