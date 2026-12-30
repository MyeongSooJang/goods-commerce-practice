package com.goods.payment.application.service;

import com.goods.payment.application.dto.ChargeConfirmCommand;
import com.goods.payment.application.dto.ChargeConfirmResult;
import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class ConfirmChargeService {

    private final ChargeRepository chargeRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final TossPaymentGateway tossPaymentGateway;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;
    private final TransactionTemplate transactionTemplate;

    public ChargeConfirmResult confirmCharge(ChargeConfirmCommand command) {
        Charge charge = findConfirmableCharge(command);
        TossPaymentConfirmation confirmation = confirmWithToss(command, charge.getId());
        return transactionTemplate.execute(status -> approveCharge(command, confirmation));
    }

    private Charge findConfirmableCharge(ChargeConfirmCommand command) {
        Charge charge = chargeRepository.findById(command.chargeId())
                .orElseThrow(ChargeNotFoundException::new);
        charge.validateConfirmable(command.pgOrderId(), new Money(command.amount()));
        return charge;
    }

    private TossPaymentConfirmation confirmWithToss(ChargeConfirmCommand command, UUID chargeId) {
        try {
            return tossPaymentGateway.confirm(command.paymentKey(), command.pgOrderId(), command.amount());
        } catch (RuntimeException exception) {
            transactionTemplate.executeWithoutResult(status -> failCharge(chargeId, exception.getMessage()));
            throw exception;
        }
    }

    private void failCharge(UUID chargeId, String failureReason) {
        Charge charge = chargeRepository.findByIdForUpdate(chargeId)
                .orElseThrow(ChargeNotFoundException::new);
        charge.fail(failureReason, timeProvider.now());
        chargeRepository.save(charge);
    }

    private ChargeConfirmResult approveCharge(ChargeConfirmCommand command, TossPaymentConfirmation confirmation) {
        Charge charge = chargeRepository.findByIdForUpdate(command.chargeId())
                .orElseThrow(ChargeNotFoundException::new);
        confirmation.validateChargeConfirmation(command.paymentKey(), command.pgOrderId(), command.amount());
        Wallet wallet = walletRepository.findByMemberIdForUpdate(charge.getMemberId())
                .orElseThrow(WalletNotFoundException::new);

        Money approvedAmount = new Money(confirmation.approvedAmount());
        charge.approve(
                approvedAmount,
                confirmation.paymentKey(),
                confirmation.approvedAt(),
                confirmation.resolveBankCode()
        );
        WalletTransaction walletTransaction = wallet.charge(
                idGenerator.generateUuid(),
                approvedAmount,
                charge.getId(),
                confirmation.approvedAt()
        );

        chargeRepository.save(charge);
        walletRepository.save(wallet);
        walletTransactionRepository.save(walletTransaction);

        return new ChargeConfirmResult(
                charge.getId(),
                charge.getChargeStatus(),
                approvedAmount.amount(),
                wallet.getBalance().amount(),
                charge.getApprovedAt()
        );
    }
}
