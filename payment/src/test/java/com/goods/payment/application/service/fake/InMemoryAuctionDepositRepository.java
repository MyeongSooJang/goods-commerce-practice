package com.goods.payment.application.service.fake;

import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryAuctionDepositRepository implements AuctionDepositRepository {

    private final Map<UUID, AuctionDeposit> byDepositId = new LinkedHashMap<>();

    @Override
    public AuctionDeposit save(AuctionDeposit auctionDeposit) {
        byDepositId.put(auctionDeposit.getAuctionDepositId(), auctionDeposit);
        return auctionDeposit;
    }

    @Override
    public void flush() {
    }

    @Override
    public Optional<AuctionDeposit> findByAuctionDepositId(UUID auctionDepositId) {
        return Optional.ofNullable(byDepositId.get(auctionDepositId));
    }

    @Override
    public Optional<AuctionDeposit> findHeldByAuctionId(UUID auctionId) {
        return byDepositId.values().stream()
                .filter(deposit -> deposit.getAuctionId().equals(auctionId) && deposit.isHeld())
                .findFirst();
    }

    @Override
    public Optional<AuctionDeposit> findHeldByAuctionIdForUpdate(UUID auctionId) {
        return findHeldByAuctionId(auctionId);
    }

    @Override
    public Optional<AuctionDeposit> findByBidIdForUpdate(UUID bidId) {
        return byDepositId.values().stream().filter(deposit -> deposit.getBidId().equals(bidId)).findFirst();
    }

    public Map<UUID, AuctionDeposit> all() {
        return byDepositId;
    }
}
