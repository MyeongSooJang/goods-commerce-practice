package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import com.goods.payment.domain.repository.AuctionDepositForfeitureRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AuctionDepositForfeitureRepositoryImpl implements AuctionDepositForfeitureRepository {

    private final AuctionDepositForfeitureJpaRepository auctionDepositForfeitureJpaRepository;

    @Override
    public AuctionDepositForfeiture save(AuctionDepositForfeiture forfeiture) {
        return auctionDepositForfeitureJpaRepository.save(forfeiture);
    }

    @Override
    public Optional<AuctionDepositForfeiture> findByAuctionDepositId(UUID auctionDepositId) {
        return auctionDepositForfeitureJpaRepository.findByAuctionDepositId(auctionDepositId);
    }
}
