package com.goods.auction.infrastructure.repository;

import com.goods.auction.common.exception.application.AuctionNotFoundException;
import com.goods.auction.common.exception.domain.ProductAlreadyInAuctionException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AuctionRepositoryImpl implements AuctionRepository {

    private static final String IN_PROGRESS_PRODUCT_CONSTRAINT = "uq_auction_product_in_progress";

    private final AuctionJpaRepository jpaRepository;

    @Override
    public Auction save(Auction auction) {
        try {
            return jpaRepository.save(auction);
        } catch (DataIntegrityViolationException e) {
            throw translate(e);
        }
    }

    private RuntimeException translate(DataIntegrityViolationException exception) {
        String message = exception.getMostSpecificCause().getMessage();
        if (message != null && message.contains(IN_PROGRESS_PRODUCT_CONSTRAINT)) {
            return new ProductAlreadyInAuctionException();
        }
        return exception;
    }

    @Override
    public Auction findById(UUID auctionId) {
        return jpaRepository.findById(auctionId)
                .orElseThrow(AuctionNotFoundException::new);
    }

    @Override
    public List<Auction> findStartable(LocalDateTime now) {
        return jpaRepository.findStartable(now);
    }

    @Override
    public List<UUID> findEndableIds(LocalDateTime now) {
        return jpaRepository.findEndableIds(now);
    }

    @Override
    public List<UUID> findPaymentExpiredIds(LocalDateTime now) {
        return jpaRepository.findPaymentExpiredIds(Auction.latestExpiredPaymentDueAt(now));
    }

    @Override
    public List<UUID> findPaymentReminderIds(LocalDateTime now) {
        return jpaRepository.findPaymentReminderIds(now, Auction.latestRemindablePaymentDueAt(now));
    }

    @Override
    public Auction findByIdWithLock(UUID auctionId) {
        return jpaRepository.findWithLock(auctionId)
                .orElseThrow(AuctionNotFoundException::new);
    }

    @Override
    public Page<Auction> findAllByStatus(AuctionStatus status, Pageable pageable) {
        return jpaRepository.findAllByStatus(status, pageable);
    }

    @Override
    public boolean existsBySellerIdAndStatus(UUID sellerId, AuctionStatus status) {
        return jpaRepository.existsBySellerIdAndStatus(sellerId, status);
    }

    @Override
    public List<Auction> findActiveByProductId(UUID productId) {
        return jpaRepository.findActiveByProductId(productId);
    }

    @Override
    public boolean existsInProgressByProductId(UUID productId) {
        return jpaRepository.existsInProgressByProductId(productId);
    }

    @Override
    public List<Auction> findAllByProductId(UUID productId) {
        return jpaRepository.findAllByProductId(productId);
    }
}
