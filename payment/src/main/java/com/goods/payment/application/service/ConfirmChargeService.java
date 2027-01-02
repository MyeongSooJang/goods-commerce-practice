package com.goods.payment.application.service;

import com.goods.payment.application.dto.ChargeConfirmCommand;
import com.goods.payment.application.dto.ChargeConfirmResult;
import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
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
        transactionTemplate.executeWithoutResult(status -> requestConfirmation(command));
        TossPaymentConfirmation confirmation = confirmWithToss(command);
        return transactionTemplate.execute(status -> approveCharge(command, confirmation));
    }

    public void recoverPendingCharge(UUID chargeId) {
        Charge charge = chargeRepository.findById(chargeId)
                .orElseThrow(ChargeNotFoundException::new);
        if (!charge.isAwaitingConfirmationResult()) {
            return;
        }

        TossPayment tossPayment = tossPaymentGateway.findPayment(charge.getPgPaymentKey());
        if (tossPayment.isUndetermined()) {
            log.warn("토스 결제 상태가 확정되지 않아 다음 주기에 다시 확인합니다. chargeId={} status={}", chargeId, tossPayment.status());
            return;
        }
        if (tossPayment.isNeverApproved()) {
            transactionTemplate.executeWithoutResult(status -> failCharge(chargeId, "토스에서 승인되지 않은 결제입니다."));
            return;
        }

        ChargeConfirmCommand command = ChargeConfirmCommand.restore(charge);
        transactionTemplate.execute(status -> approveCharge(command, tossPayment.createConfirmation()));
    }

    private void requestConfirmation(ChargeConfirmCommand command) {
        Charge charge = chargeRepository.findByIdForUpdate(command.chargeId())
                .orElseThrow(ChargeNotFoundException::new);
        charge.requestConfirmation(command.pgOrderId(),
                                   new Money(command.amount()),
                                   command.paymentKey());
        chargeRepository.save(charge);
    }

    private TossPaymentConfirmation confirmWithToss(ChargeConfirmCommand command) {
        try {
            return tossPaymentGateway.confirm(command.paymentKey(), command.pgOrderId(), command.amount());
        } catch (PaymentGatewayRejectedException exception) {
            transactionTemplate.executeWithoutResult(status -> failCharge(command.chargeId(), exception.getMessage()));
            throw exception;
        } catch (PaymentGatewayException exception) {
            log.error("토스 승인 결과를 알 수 없어 충전을 대기 상태로 남깁니다. chargeId={}", command.chargeId(), exception);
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
        confirmation.validateChargeConfirmation(command.paymentKey(), command.pgOrderId(), new Money(command.amount()));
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
