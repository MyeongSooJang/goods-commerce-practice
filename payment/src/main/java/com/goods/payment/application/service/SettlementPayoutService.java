package com.goods.payment.application.service;

import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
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
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;

    public void payout(SettlementPayoutCommand command) {
        LocalDateTime now = timeProvider.now();
        try {
            if (isAlreadyPaid(command)) {
                paymentEventPort.announceSettlementPayoutSucceeded(command, now);
                return;
            }
            Wallet sellerWallet = walletRepository.findByMemberId(command.sellerMemberId())
                    .orElseThrow(WalletNotFoundException::new);
            WalletTransaction settlementTransaction = sellerWallet.receiveSettlement(identifierGenerator.generateUuid(),
                                                                                    new Money(command.payoutAmount()),
                                                                                    command.settlementId(),
                                                                                    command.settlementType(),
                                                                                    now);
            walletRepository.save(sellerWallet);
            walletTransactionRepository.save(settlementTransaction);
            paymentEventPort.announceSettlementPayoutSucceeded(command, now);
        } catch (WalletNotFoundException exception) {
            log.error("정산 지급에 실패했습니다. 판매자 지갑이 없습니다. settlementId={}", command.settlementId());
            paymentEventPort.announceSettlementPayoutWalletNotFound(command, now);
        }
    }

    private boolean isAlreadyPaid(SettlementPayoutCommand command) {
        return walletTransactionRepository
                .findByReferenceIdAndReferenceType(command.settlementId(), command.settlementType())
                .isPresent();
    }
}
