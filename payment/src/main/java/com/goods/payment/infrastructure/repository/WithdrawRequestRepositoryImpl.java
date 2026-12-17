package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import com.goods.payment.domain.repository.WithdrawRequestRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class WithdrawRequestRepositoryImpl implements WithdrawRequestRepository {

    private final WithdrawRequestJpaRepository withdrawRequestJpaRepository;

    public WithdrawRequestRepositoryImpl(WithdrawRequestJpaRepository withdrawRequestJpaRepository) {
        this.withdrawRequestJpaRepository = withdrawRequestJpaRepository;
    }

    @Override
    public WithdrawRequest save(WithdrawRequest withdrawRequest) {
        return withdrawRequestJpaRepository.save(withdrawRequest);
    }

    @Override
    public Page<WithdrawRequest> findByMemberId(UUID memberId, Pageable pageable) {
        return withdrawRequestJpaRepository.findByMemberId(memberId, pageable);
    }

    @Override
    public Optional<WithdrawRequest> findById(UUID withdrawRequestId) {
        return withdrawRequestJpaRepository.findById(withdrawRequestId);
    }

    @Override
    public Optional<WithdrawRequest> findByIdForUpdate(UUID withdrawRequestId) {
        return withdrawRequestJpaRepository.findByIdForUpdate(withdrawRequestId);
    }

    @Override
    public boolean existsProcessingByMemberId(UUID memberId) {
        return withdrawRequestJpaRepository.existsByMemberIdAndStatus(memberId, WithdrawStatus.PROCESSING);
    }
}
