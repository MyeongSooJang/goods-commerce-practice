package com.goods.auction.application.service.fake;

import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.repository.BidRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class InMemoryBidRepository implements BidRepository {

    private final Map<UUID, Bid> bids = new LinkedHashMap<>();

    @Override
    public Bid save(Bid bid) {
        bids.put(bid.getBidId(), bid);
        return bid;
    }

    @Override
    public Optional<Bid> findById(UUID bidId) {
        return Optional.ofNullable(bids.get(bidId));
    }

    @Override
    public List<Bid> findAllByBidIds(Collection<UUID> bidIds) {
        return bidIds.stream().distinct().map(bids::get).filter(bid -> bid != null).toList();
    }

    @Override
    public Optional<Bid> findActiveByAuctionId(UUID auctionId) {
        return bids.values().stream()
                .filter(bid -> bid.getAuction().getAuctionId().equals(auctionId) && bid.isActive())
                .findFirst();
    }

    @Override
    public Optional<Bid> findWinner(UUID auctionId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Bid> findWonBid(UUID auctionId, UUID bidderId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Bid> findSecondBid(UUID auctionId, UUID excludedBidderId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsPendingBid(UUID auctionId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean existsPendingBid(UUID auctionId, UUID bidderId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Page<Bid> findAllByAuctionId(UUID auctionId, Pageable pageable) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Map<BidStatus, Long> countByStatusForAuction(UUID auctionId) {
        throw new UnsupportedOperationException();
    }
}
