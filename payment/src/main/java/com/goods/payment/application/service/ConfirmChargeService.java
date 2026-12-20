package com.goods.payment.application.service;

import com.goods.payment.domain.service.TossPaymentConfirmation;
import java.math.BigDecimal;
import com.goods.payment.application.dto.ChargeConfirmCommand;
import com.goods.payment.application.dto.ChargeConfirmResult;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TossPaymentGateway;
import com.goods.payment.domain.model.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
/**
 * 충전 승인 유스케이스를 담당한다.
 * 요청 단계에서 생성된 PENDING charge를 기준으로 PG 승인 결과를 검증하고,
 * 승인 성공 시 charge와 wallet을 함께 반영한다.
 */
@RequiredArgsConstructor
public class ConfirmChargeService {

    private final ChargeRepository chargeRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final TossPaymentGateway tossPaymentGateway;
    private final IdGenerator idGenerator;
    private final ChargeFailureRecorder chargeFailureRecorder;

    /**
     * charge 요청 정보와 PG 승인 응답을 대조한 뒤 wallet 잔액을 증가시킨다.
     * PG 호출이 실패하면 charge만 FAILED로 기록하고 wallet 변경은 수행하지 않는다.
     */
    public ChargeConfirmResult confirmCharge(ChargeConfirmCommand command) {
        Charge charge = chargeRepository.findById(command.chargeId())
                .orElseThrow(ChargeNotFoundException::new);
        charge.validateConfirmable(command.pgOrderId(), command.amount());

        TossPaymentConfirmation confirmation;
        try {
            confirmation = tossPaymentGateway.confirm(
                    command.paymentKey(),
                    command.pgOrderId(),
                    command.amount().longValueExact()
            );
        } catch (RuntimeException e) {
            chargeFailureRecorder.recordConfirmFailure(charge.getId(), e.getMessage());
            throw e;
        }
        confirmation.validateChargeConfirmation(command.paymentKey(), command.pgOrderId(), command.amount());
        // 지갑을 조회
        Wallet wallet = walletRepository.findByWalletId(charge.getWalletId())
                .orElseThrow(WalletNotFoundException::new);
        // 승인 결과 db에 반영
        charge.approve(
                BigDecimal.valueOf(confirmation.approvedAmount()),
                confirmation.paymentKey(),
                confirmation.approvedAt(),
                confirmation.resolveBankCode()
        );

        Money approvedAmount = new Money(confirmation.approvedAmount());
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
                charge.getApprovedAmount(),
                BigDecimal.valueOf(wallet.getBalance().amount()),
                charge.getApprovedAt()
        );
    }
}
