package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.enumtype.CardTransactionStatus;
import com.goods.payment.domain.enumtype.CardTransactionType;
import com.goods.payment.domain.repository.CardTransactionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class CardTransactionRepositoryImpl implements CardTransactionRepository {

    private final CardTransactionJpaRepository cardTransactionJpaRepository;

    public CardTransactionRepositoryImpl(CardTransactionJpaRepository cardTransactionJpaRepository) {
        this.cardTransactionJpaRepository = cardTransactionJpaRepository;
    }

    @Override
    public CardTransaction save(CardTransaction cardTransaction) {
        return cardTransactionJpaRepository.save(cardTransaction);
    }

    @Override
    public List<CardTransaction> saveAll(Iterable<CardTransaction> cardTransactions) {
        return cardTransactionJpaRepository.saveAll(cardTransactions);
    }

    @Override
    public Optional<CardTransaction> findById(UUID id) {
        return cardTransactionJpaRepository.findById(id);
    }

    @Override
    public List<CardTransaction> findByTransactionGroupId(UUID transactionGroupId) {
        return cardTransactionJpaRepository.findByTransactionGroupId(transactionGroupId);
    }

    @Override
    public List<CardTransaction> findPaymentsByPgOrderId(String pgOrderId) {
        return cardTransactionJpaRepository.findByPgOrderIdAndTransactionType(pgOrderId, CardTransactionType.PAYMENT);
    }

    @Override
    public List<UUID> findPendingPaymentGroupIdsRequestedBefore(LocalDateTime requestedBefore) {
        return cardTransactionJpaRepository.findGroupIdsByTypeAndStatusRequestedBefore(
                CardTransactionType.PAYMENT,
                CardTransactionStatus.PENDING,
                requestedBefore
        );
    }

    @Override
    public List<CardTransaction> findSuccessfulPaymentsByOrderItemIds(List<UUID> orderItemIds) {
        return cardTransactionJpaRepository.findSuccessfulPaymentsByOrderItemIds(
                orderItemIds,
                CardTransactionType.PAYMENT,
                CardTransactionStatus.SUCCESS
        );
    }

    @Override
    public List<CardTransaction> findSuccessfulCancelsByRelatedTransactionIds(List<UUID> relatedTransactionIds) {
        return cardTransactionJpaRepository.findSuccessfulCancelsByRelatedTransactionIds(
                relatedTransactionIds,
                CardTransactionType.CANCEL,
                CardTransactionStatus.SUCCESS
        );
    }
}
