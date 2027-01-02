package com.goods.payment.domain.repository;

import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import java.util.Optional;
import java.util.UUID;

public interface AuctionDepositForfeitureRepository {

    AuctionDepositForfeiture save(AuctionDepositForfeiture forfeiture);

    Optional<AuctionDepositForfeiture> findByAuctionDepositId(UUID auctionDepositId);
}
