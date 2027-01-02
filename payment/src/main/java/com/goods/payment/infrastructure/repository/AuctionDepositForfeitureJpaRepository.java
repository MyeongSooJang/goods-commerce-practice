package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuctionDepositForfeitureJpaRepository extends JpaRepository<AuctionDepositForfeiture, UUID> {

    Optional<AuctionDepositForfeiture> findByAuctionDepositId(UUID auctionDepositId);
}
