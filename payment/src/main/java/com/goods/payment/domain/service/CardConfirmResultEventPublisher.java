package com.goods.payment.domain.service;

import java.util.UUID;

public interface CardConfirmResultEventPublisher {

    void publishConfirmSucceeded(UUID orderId);

    void publishConfirmFailed(UUID orderId, String failReason);
}
