package com.goods.auction.domain.repository;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AuctionRepository {

    Auction save(Auction auction);

    Auction findById(UUID auctionId);

    Auction findByIdWithLock(UUID auctionId);

    Page<Auction> findAllByStatus(AuctionStatus status, Pageable pageable);

    boolean existsBySellerIdAndStatus(UUID sellerId, AuctionStatus status);

    List<Auction> findStartable(LocalDateTime now);

    List<UUID> findEndableIds(LocalDateTime now);

    List<UUID> findPaymentExpiredIds(LocalDateTime now);

    List<UUID> findPaymentReminderIds(LocalDateTime now);

    List<Auction> findActiveByProductId(UUID productId);

    boolean existsInProgressByProductId(UUID productId);

    List<Auction> findAllByProductId(UUID productId);
}
