package com.goods.payment.application.service;

import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.service.TimeProvider;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChargeFailureRecorder {

    private final ChargeRepository chargeRepository;
    private final TimeProvider timeProvider;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordConfirmFailure(UUID chargeId, String failureReason) {
        Charge charge = chargeRepository.findById(chargeId)
                .orElseThrow(ChargeNotFoundException::new);
        charge.fail(failureReason, timeProvider.now());
        chargeRepository.save(charge);
    }
}
