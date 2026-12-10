package com.goods.settlement.application.dto;

import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.domain.enumtype.PayoutResultStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * payment가 알려 온 정산 지급 결과를 settlement 상태에 반영하기 위한 입력이다.
 * requestEventId는 원인 지급 요청 이벤트의 eventId로, 로그 추적에만 쓴다.
 */
public record PayoutResultCommand(
        UUID requestEventId,
        UUID settlementId,
        BigDecimal payoutAmount,
        PayoutResultStatus resultStatus,
        PayoutFailureReason failureReason,
        LocalDateTime processedAt
) {
}
