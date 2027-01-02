package com.goods.auction.application.service.fake;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class InMemoryAuctionRepository implements AuctionRepository {

    private final Map<UUID, Auction> auctions = new HashMap<>();

    @Override
    public Auction save(Auction auction) {
        auctions.put(auction.getAuctionId(), auction);
        return auction;
    }

    @Override
    public Auction findById(UUID auctionId) {
        return auctions.get(auctionId);
    }

    @Override
    public Auction findByIdWithLock(UUID auctionId) {
        return findById(auctionId);
    }

    @Override
    public Page<Auction> findAllByStatus(AuctionStatus status, Pageable pageable) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsBySellerIdAndStatus(UUID sellerId, AuctionStatus status) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Auction> findStartable(LocalDateTime now) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<UUID> findEndableIds(LocalDateTime now) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<UUID> findPaymentExpiredIds(LocalDateTime now) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<UUID> findPaymentReminderIds(LocalDateTime now) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Auction> findActiveByProductId(UUID productId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Auction> findAllByProductId(UUID productId) {
        return auctions.values().stream().filter(auction -> auction.getProductId().equals(productId)).toList();
    }

    @Override
    public boolean existsInProgressByProductId(UUID productId) {
        return auctions.values().stream().anyMatch(auction -> auction.getProductId().equals(productId));
    }
}
