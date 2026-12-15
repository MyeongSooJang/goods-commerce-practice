package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.PgPaymentRecord;
import com.goods.payment.domain.repository.PgPaymentRecordRepository;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class PgPaymentRecordRepositoryImpl implements PgPaymentRecordRepository {

    private final PgPaymentRecordJpaRepository pgPaymentRecordJpaRepository;

    public PgPaymentRecordRepositoryImpl(PgPaymentRecordJpaRepository pgPaymentRecordJpaRepository) {
        this.pgPaymentRecordJpaRepository = pgPaymentRecordJpaRepository;
    }

    @Override
    public PgPaymentRecord save(PgPaymentRecord pgPaymentRecord) {
        return pgPaymentRecordJpaRepository.save(pgPaymentRecord);
    }

    @Override
    public List<PgPaymentRecord> findByPaymentKey(String paymentKey) {
        return pgPaymentRecordJpaRepository.findByPaymentKeyOrderByRecordedAtAsc(paymentKey);
    }
}
