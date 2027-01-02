package com.goods.payment.domain.service;

import java.time.LocalDateTime;
import java.util.UUID;

public interface CardConfirmResultEventPublisher {

    void publishConfirmSucceeded(UUID orderId,
                                 LocalDateTime approvedAt);

    void publishConfirmFailed(UUID orderId, String failReason);

    void publishApprovalCanceled(UUID orderId,
                                 LocalDateTime approvedAt,
                                 String cancelReason);
}
