package com.goods.payment.domain.repository;

import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRefundRepository {

    PaymentRefund save(PaymentRefund paymentRefund);

    Optional<PaymentRefund> findByRefundId(UUID refundId);

    Optional<PaymentRefund> findByOrderCancelRequestId(UUID orderCancelRequestId);

    Optional<PaymentRefund> findLatestByOrderId(UUID orderId);

    List<PaymentRefund> findAllByRefundStatusAndUpdatedAtBefore(PaymentRefundStatus refundStatus, LocalDateTime updatedBefore);

    List<PaymentRefund> findAllByOrderIdAndRefundStatus(UUID orderId, PaymentRefundStatus refundStatus);
}
