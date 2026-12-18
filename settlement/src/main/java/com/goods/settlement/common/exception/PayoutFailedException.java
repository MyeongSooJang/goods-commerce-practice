package com.goods.settlement.common.exception;

import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import lombok.Getter;

@Getter
public class PayoutFailedException extends RuntimeException {

    private final PayoutFailureReason failureReason;

    public PayoutFailedException(PayoutFailureReason failureReason, Throwable cause) {
        super("정산 지급에 실패했습니다. reason=" + failureReason, cause);
        this.failureReason = failureReason;
    }
}
