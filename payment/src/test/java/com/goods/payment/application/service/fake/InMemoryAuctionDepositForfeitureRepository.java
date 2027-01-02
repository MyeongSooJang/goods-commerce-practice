package com.goods.payment.application.service.fake;

import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import com.goods.payment.domain.repository.AuctionDepositForfeitureRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryAuctionDepositForfeitureRepository implements AuctionDepositForfeitureRepository {

    private final Map<UUID, AuctionDepositForfeiture> byForfeitureId = new LinkedHashMap<>();

    @Override
    public AuctionDepositForfeiture save(AuctionDepositForfeiture forfeiture) {
        byForfeitureId.put(forfeiture.getId(), forfeiture);
        return forfeiture;
    }

    @Override
    public Optional<AuctionDepositForfeiture> findByAuctionDepositId(UUID auctionDepositId) {
        return byForfeitureId.values().stream()
                .filter(forfeiture -> forfeiture.getAuctionDepositId().equals(auctionDepositId))
                .findFirst();
    }

    public List<AuctionDepositForfeiture> all() {
        return new ArrayList<>(byForfeitureId.values());
    }
}
