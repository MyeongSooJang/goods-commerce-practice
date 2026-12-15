package com.goods.payment.domain.repository;

import com.goods.payment.domain.entity.CardTransaction;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CardTransactionRepository {

    CardTransaction save(CardTransaction cardTransaction);

    List<CardTransaction> saveAll(Iterable<CardTransaction> cardTransactions);

    Optional<CardTransaction> findById(UUID id);

    List<CardTransaction> findByTransactionGroupId(UUID transactionGroupId);

    List<UUID> findPendingPaymentGroupIdsRequestedBefore(LocalDateTime requestedBefore);

    List<CardTransaction> findPaymentsByPgOrderId(String pgOrderId);

    List<CardTransaction> findSuccessfulPaymentsByOrderItemIds(List<UUID> orderItemIds);

    List<CardTransaction> findSuccessfulCancelsByRelatedTransactionIds(List<UUID> relatedTransactionIds);
}
