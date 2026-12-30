package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.enumtype.ChargeStatus;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChargeFailureRecorder 테스트")
class ChargeFailureRecorderTest {

    private final UUID chargeId = UUID.randomUUID();
    private final LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);

    @Mock
    private ChargeRepository chargeRepository;

    @Mock
    private TimeProvider timeProvider;

    @InjectMocks
    private ChargeFailureRecorder chargeFailureRecorder;

    @Test
    @DisplayName("대기 중인 충전을 CONFIRM_FAILED로 기록하고 저장한다")
    void recordConfirmFailure_pendingCharge_marksFailedAndSaves() {
        Charge charge = Charge.create(
                chargeId, UUID.randomUUID(), UUID.randomUUID(), new Money(10_000L), "CHARGE-1", now
        );
        given(chargeRepository.findById(chargeId)).willReturn(Optional.of(charge));
        given(timeProvider.now()).willReturn(now.plusMinutes(3));

        chargeFailureRecorder.recordConfirmFailure(chargeId, "confirm rejected");

        assertThat(charge.getChargeStatus()).isEqualTo(ChargeStatus.CONFIRM_FAILED);
        assertThat(charge.getFailureReason()).isEqualTo("confirm rejected");
        verify(chargeRepository).save(charge);
    }

    @Test
    @DisplayName("충전이 없으면 ChargeNotFoundException이 발생한다")
    void recordConfirmFailure_missingCharge_throwsException() {
        given(chargeRepository.findById(chargeId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> chargeFailureRecorder.recordConfirmFailure(chargeId, "reason"))
                .isInstanceOf(ChargeNotFoundException.class);
    }
}
