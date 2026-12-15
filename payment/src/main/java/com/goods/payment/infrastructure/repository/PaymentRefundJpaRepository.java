package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRefundJpaRepository extends JpaRepository<PaymentRefund, UUID> {

    Optional<PaymentRefund> findByOrderCancelRequestId(UUID orderCancelRequestId);

    Optional<PaymentRefund> findFirstByOrderIdOrderByCreatedAtDesc(UUID orderId);

    List<PaymentRefund> findAllByRefundStatusAndUpdatedAtBeforeOrderByCreatedAtAsc(PaymentRefundStatus refundStatus, LocalDateTime updatedBefore);

    List<PaymentRefund> findAllByOrderIdAndRefundStatus(UUID orderId, PaymentRefundStatus refundStatus);
}
