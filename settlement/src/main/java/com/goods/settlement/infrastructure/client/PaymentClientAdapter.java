package com.goods.settlement.infrastructure.client;

import com.goods.settlement.application.port.PaymentPort;
import com.goods.settlement.common.exception.PayoutFailedException;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.infrastructure.client.dto.SettlementDepositRequest;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentClientAdapter implements PaymentPort {

    private final PaymentClient paymentClient;

    @Override
    public void depositSettlement(Settlement settlement) {
        try {
            paymentClient.depositSettlementPayout(new SettlementDepositRequest(
                    settlement.getSettlementId(),
                    settlement.getSellerId(),
                    settlement.getFinalSettlementAmount().longValueExact()
            ));
        } catch (ArithmeticException exception) {
            throw new PayoutFailedException(PayoutFailureReason.INVALID_PAYOUT_AMOUNT, exception);
        } catch (FeignException.BadRequest exception) {
            throw new PayoutFailedException(PayoutFailureReason.INVALID_PAYOUT_AMOUNT, exception);
        } catch (FeignException exception) {
            throw new PayoutFailedException(PayoutFailureReason.INTERNAL_ERROR, exception);
        }
    }
}
