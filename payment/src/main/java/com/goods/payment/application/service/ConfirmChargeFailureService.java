package com.goods.payment.application.service;

import com.goods.payment.application.dto.ChargeConfirmFailureCommand;
import com.goods.payment.application.dto.ChargeConfirmFailureResult;
import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.service.TimeProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class ConfirmChargeFailureService {

    private final ChargeRepository chargeRepository;
    private final TimeProvider timeProvider;

    public ChargeConfirmFailureResult confirmChargeFailure(ChargeConfirmFailureCommand command) {
        Charge charge = chargeRepository.findByPgOrderIdForUpdate(command.orderId())
                .orElseThrow(ChargeNotFoundException::new);

        if (!charge.isRedirectFailed()) {
            charge.failAtRedirect(command.failureCode(), command.failureMessage(), timeProvider.now());
            chargeRepository.save(charge);
        }

        return new ChargeConfirmFailureResult(
                charge.getId(),
                charge.getChargeStatus(),
                charge.getPgOrderId(),
                charge.getFailureReason(),
                charge.getFailedAt()
        );
    }
}
