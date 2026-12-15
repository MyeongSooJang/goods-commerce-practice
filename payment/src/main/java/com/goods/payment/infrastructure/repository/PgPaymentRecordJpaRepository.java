package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.PgPaymentRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PgPaymentRecordJpaRepository extends JpaRepository<PgPaymentRecord, UUID> {

    List<PgPaymentRecord> findByPaymentKeyOrderByRecordedAtAsc(String paymentKey);
}
