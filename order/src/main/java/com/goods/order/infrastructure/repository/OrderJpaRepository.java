package com.goods.order.infrastructure.repository;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.OrderType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderJpaRepository extends JpaRepository<Order, UUID> {

    @Query("""
        select distinct o from Order o join o.items i
        where o.buyerId = :buyerId
          and (:orderType is null or o.orderType = :orderType)
          and (:keyword is null or i.productNameSnapshot like %:keyword%)
          and (o.orderType = com.goods.order.domain.enumtype.OrderType.AUCTION or o.status <> com.goods.order.domain.enumtype.OrderStatus.CREATED)
          and o.createdAt >= :startDate
          and o.createdAt <= :endDate
        """)
    Page<Order> findByBuyerIdAndOrderType(@Param("buyerId") UUID buyerId, @Param("orderType") OrderType orderType, @Param("keyword") String keyword, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate, Pageable pageable);

    @Query("""
    select o from Order o
    left join fetch o.items
    where o.orderId = :orderId
      and o.buyerId = :buyerId
""")
    Optional<Order> findByOrderIdAndBuyerId(UUID orderId, UUID buyerId);

    Optional<Order> findByOrderId(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderId = :orderId")
    Optional<Order> findByOrderIdForUpdate(@Param("orderId") UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderId = :orderId and o.buyerId = :buyerId")
    Optional<Order> findByOrderIdAndBuyerIdForUpdate(@Param("orderId") UUID orderId, @Param("buyerId") UUID buyerId);

    @Query("""
    select o from Order o
    left join fetch o.items
    where o.status = :status
      and o.deliveredAt < :threshold
""")
    List<Order> findByStatusAndDeliveredAtBefore(OrderStatus status, LocalDateTime threshold);

    boolean existsByOrderNumber(String orderNumber);

    @Query("""
        select count(o) > 0 from Order o
        where o.buyerId = :buyerId
          and o.status not in (
              com.goods.order.domain.enumtype.OrderStatus.COMPLETED,
              com.goods.order.domain.enumtype.OrderStatus.CANCELED
          )
          and (o.orderType = com.goods.order.domain.enumtype.OrderType.AUCTION or o.status <> com.goods.order.domain.enumtype.OrderStatus.CREATED)
        """)
    boolean existsActiveByBuyerId(@Param("buyerId") UUID buyerId);

    boolean existsByAuctionId(UUID auctionId);

    boolean existsByAuctionIdAndBuyerId(UUID auctionId, UUID buyerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.auctionId = :auctionId")
    List<Order> findAllByAuctionIdForUpdate(@Param("auctionId") UUID auctionId);
}
