package com.goods.payment.domain.repository;

import com.goods.payment.domain.entity.PgPaymentRecord;
import java.util.List;

public interface PgPaymentRecordRepository {

    PgPaymentRecord save(PgPaymentRecord pgPaymentRecord);

    List<PgPaymentRecord> findByPaymentKey(String paymentKey);
}
