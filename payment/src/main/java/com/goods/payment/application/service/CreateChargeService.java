package com.goods.payment.application.service;

import com.goods.payment.application.dto.ChargeCreateCommand;
import com.goods.payment.application.dto.ChargeCreateResult;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
/**
 * 충전 요청 생성 유스케이스를 담당한다.
 * 실제 충전 승인과 지갑 잔액 반영은 별도 confirm 단계에서 처리하고,
 * 이 서비스는 PG 주문 식별자와 PENDING charge 생성까지만 책임진다.
 */
@RequiredArgsConstructor
public class CreateChargeService {

    private final ChargeRepository chargeRepository;
    private final WalletRepository walletRepository;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;

    /**
     * 충전 요청을 검증한 뒤 wallet 소유 여부를 확인하고 PENDING charge를 생성한다.
     * 이 단계에서는 외부 PG를 호출하지 않으므로 금액은 아직 지갑에 반영되지 않는다.
     */
    public ChargeCreateResult createCharge(ChargeCreateCommand command) {
        LocalDateTime requestedAt = timeProvider.now();
        Wallet wallet = walletRepository.findOrCreateByMemberId(
                Wallet.create(idGenerator.generateUuid(), command.memberId(), requestedAt));

        // uuid를 이용하여 orderId를 생성하기 위한 과정
        UUID chargeId = idGenerator.generateUuid();
        String pgOrderId = idGenerator.generateChargePgOrderId(chargeId);

        Charge charge = Charge.create(
                chargeId,
                command.memberId(),
                wallet.getId(),
                new Money(command.amount()),
                pgOrderId,
                requestedAt
        );

        // JPA를 이용하여 데이터 등록
        chargeRepository.save(charge);

        return new ChargeCreateResult(
                charge.getId(),
                wallet.getId(),
                charge.getPgOrderId(),
                charge.getRequestedAmount().amount(),
                charge.getChargeStatus()
        );
    }
}
