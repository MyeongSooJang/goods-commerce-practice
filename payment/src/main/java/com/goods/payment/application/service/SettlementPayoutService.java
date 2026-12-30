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
import java.util.UUID;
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
        Wallet sellerWallet = findOrCreateWalletForUpdate(command.sellerMemberId(), now);
        if (existsSettlementDeposit(command.settlementId())) {
            log.info("[SettlementAlreadyDeposited] settlementId={}", command.settlementId());
            return;
        }
        Money payoutAmount = new Money(command.payoutAmount());
        WalletTransaction settlementTransaction = sellerWallet.depositSettlement(idGenerator.generateUuid(),
                                                                                 payoutAmount,
                                                                                 command.settlementId(),
                                                                                 now);

        saveDepositRecords(sellerWallet, settlementTransaction);
        paymentEventPort.announceSettlementPayoutSucceeded(command, now);
    }

    private Wallet findOrCreateWalletForUpdate(UUID sellerMemberId, LocalDateTime now) {
        Wallet newWallet = Wallet.create(idGenerator.generateUuid(), sellerMemberId, now);
        return walletRepository.findOrCreateForUpdate(newWallet);
    }

    private boolean existsSettlementDeposit(UUID settlementId) {
        return walletTransactionRepository.existsByReferenceIdAndReferenceType(
                settlementId,
                WalletTransactionReferenceType.SETTLEMENT);
    }

    private void saveDepositRecords(Wallet sellerWallet, WalletTransaction settlementTransaction) {
        walletRepository.save(sellerWallet);
        walletTransactionRepository.save(settlementTransaction);
    }
}
