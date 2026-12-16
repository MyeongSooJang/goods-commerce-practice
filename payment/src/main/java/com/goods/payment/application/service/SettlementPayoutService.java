package com.goods.payment.application.service;

import com.goods.payment.application.dto.CreateWalletCommand;
import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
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

    public void payout(SettlementPayoutCommand command) {
        LocalDateTime now = timeProvider.now();
        if (isAlreadyPaid(command)) {
            paymentEventPort.announceSettlementPayoutSucceeded(command, now);
            return;
        }
        Wallet sellerWallet = walletCreateService.findOrCreateWallet(
                new CreateWalletCommand(command.sellerMemberId(), now));
        WalletTransaction settlementTransaction = sellerWallet.receiveSettlement(idGenerator.generateUuid(),
                                                                                new Money(command.payoutAmount()),
                                                                                command.settlementId(),
                                                                                command.settlementType(),
                                                                                now);
        walletRepository.save(sellerWallet);
        walletTransactionRepository.save(settlementTransaction);
        paymentEventPort.announceSettlementPayoutSucceeded(command, now);
    }

    private boolean isAlreadyPaid(SettlementPayoutCommand command) {
        return walletTransactionRepository
                .findByReferenceIdAndReferenceType(command.settlementId(), command.settlementType())
                .isPresent();
    }
}
