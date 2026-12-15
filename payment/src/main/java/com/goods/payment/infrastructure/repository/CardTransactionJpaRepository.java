package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.enumtype.CardTransactionStatus;
import com.goods.payment.domain.enumtype.CardTransactionType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardTransactionJpaRepository extends JpaRepository<CardTransaction, UUID> {

    List<CardTransaction> findByTransactionGroupId(UUID transactionGroupId);

    List<CardTransaction> findByPgOrderIdAndTransactionType(String pgOrderId, CardTransactionType transactionType);

    @Query("""
            select distinct cardTransaction.transactionGroupId
            from CardTransaction cardTransaction
            where cardTransaction.transactionType = :transactionType
              and cardTransaction.transactionStatus = :transactionStatus
              and cardTransaction.requestedAt < :requestedBefore
            """)
    List<UUID> findGroupIdsByTypeAndStatusRequestedBefore(
            @Param("transactionType") CardTransactionType transactionType,
            @Param("transactionStatus") CardTransactionStatus transactionStatus,
            @Param("requestedBefore") LocalDateTime requestedBefore
    );

    @Query("""
            select cardTransaction
            from CardTransaction cardTransaction
            where cardTransaction.referenceId in :orderItemIds
              and cardTransaction.transactionType = :transactionType
              and cardTransaction.transactionStatus = :transactionStatus
            """)
    List<CardTransaction> findSuccessfulPaymentsByOrderItemIds(
            @Param("orderItemIds") List<UUID> orderItemIds,
            @Param("transactionType") CardTransactionType transactionType,
            @Param("transactionStatus") CardTransactionStatus transactionStatus
    );

    @Query("""
            select cardTransaction
            from CardTransaction cardTransaction
            where cardTransaction.relatedTransactionId in :relatedTransactionIds
              and cardTransaction.transactionType = :transactionType
              and cardTransaction.transactionStatus = :transactionStatus
            """)
    List<CardTransaction> findSuccessfulCancelsByRelatedTransactionIds(
            @Param("relatedTransactionIds") List<UUID> relatedTransactionIds,
            @Param("transactionType") CardTransactionType transactionType,
            @Param("transactionStatus") CardTransactionStatus transactionStatus
    );
}
