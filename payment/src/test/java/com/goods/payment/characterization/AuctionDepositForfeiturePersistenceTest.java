package com.goods.payment.characterization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.application.dto.AuctionDepositCommand;
import com.goods.payment.application.service.AuctionDepositForfeitService;
import com.goods.payment.application.service.AuctionDepositRefundService;
import com.goods.payment.application.service.AuctionDepositService;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class AuctionDepositForfeiturePersistenceTest extends PaymentCharacterizationTest {

    @Autowired
    private AuctionDepositService auctionDepositService;

    @Autowired
    private AuctionDepositForfeitService auctionDepositForfeitService;

    @Autowired
    private AuctionDepositRefundService auctionDepositRefundService;

    @Autowired
    private EntityManager entityManager;

    @Test
    void 몰수와_몰수_뒤_반환이_DB에_남는다() {
        UUID bidderId = memberWithBalance(10_000);
        UUID bidId = holdDeposit(bidderId);

        auctionDepositForfeitService.forfeit(bidId);
        reload();

        assertThat(depositStatusOf(bidId)).isEqualTo("FORFEITED");
        assertThat(forfeitureOf(bidId))
                .containsEntry("forfeited_amount", 3_000L)
                .containsEntry("reason", "UNPAID_AFTER_WIN")
                .containsEntry("returned_at", null);

        auctionDepositRefundService.refund(bidId);
        reload();

        assertThat(depositStatusOf(bidId)).isEqualTo("REFUNDED");
        assertThat(forfeitureOf(bidId).get("returned_at")).isNotNull();
        assertThat(balanceOf(bidderId)).isEqualTo(10_000);
    }

    @Test
    void 한_보증금에_몰수_내역을_두_건_남길_수_없다() {
        UUID bidId = holdDeposit(memberWithBalance(10_000));
        auctionDepositForfeitService.forfeit(bidId);
        reload();

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO payment.auction_deposit_forfeiture
                SELECT ?, auction_deposit_id, bid_id, auction_id, bidder_id,
                       forfeited_amount, reason, forfeited_at, returned_at
                FROM payment.auction_deposit_forfeiture WHERE bid_id = ?
                """, UUID.randomUUID(), bidId))
                .isInstanceOf(DuplicateKeyException.class);
    }

    private UUID holdDeposit(UUID bidderId) {
        UUID bidId = UUID.randomUUID();
        auctionDepositService.processAuctionDeposit(
                new AuctionDepositCommand(bidId, UUID.randomUUID(), bidderId, 3_000L));
        return bidId;
    }

    private void reload() {
        entityManager.flush();
        entityManager.clear();
    }

    private String depositStatusOf(UUID bidId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM payment.auction_deposit WHERE bid_id = ?", String.class, bidId);
    }

    private Map<String, Object> forfeitureOf(UUID bidId) {
        return jdbcTemplate.queryForMap(
                "SELECT * FROM payment.auction_deposit_forfeiture WHERE bid_id = ?", bidId);
    }
}
