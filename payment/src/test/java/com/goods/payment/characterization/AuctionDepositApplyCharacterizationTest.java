package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.application.service.AuctionDepositForfeitService;
import com.goods.payment.application.service.AuctionDepositRefundService;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.AuctionDepositStatus;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.infrastructure.messaging.kafka.OrderPurchaseConfirmedEventConsumer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class AuctionDepositApplyCharacterizationTest extends PaymentCharacterizationTest {

    private static final String SETTLEMENT_CANDIDATE_CREATED = "SETTLEMENT_CANDIDATE_CREATED";

    @Autowired
    private OrderPurchaseConfirmedEventConsumer consumer;

    @Autowired
    private AuctionDepositRepository auctionDepositRepository;

    @Autowired
    private AuctionDepositForfeitService auctionDepositForfeitService;

    @Autowired
    private AuctionDepositRefundService auctionDepositRefundService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private final UUID sellerId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID auctionId = UUID.randomUUID();

    @Test
    void 낙찰_주문이_구매확정되면_보증금을_합친_금액으로_정산_후보가_발행되고_지갑은_그대로다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture won = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(won));
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // then
        assertThat(escrowOf(orderId, won.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.RELEASED);
        assertThat(escrowAmount(orderId, won.orderItemId())).isEqualTo(110_000);
        assertThat(escrowOf(orderId, won.orderItemId()).getOriginalAmount()).isEqualTo(new Money(99_000));
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.APPLIED);
        assertThat(grossAmounts(won)).containsExactly(110_000L);
        assertThat(balanceOf(buyerId)).isZero();
    }

    @Test
    void 같은_구매확정이_다시_와도_보증금과_정산_후보는_한_번만_반영된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture won = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(won));
        holdDeposit(buyerId);
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // when
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // then
        assertThat(escrowAmount(orderId, won.orderItemId())).isEqualTo(110_000);
        assertThat(grossAmounts(won)).containsExactly(110_000L);
    }

    @Test
    void 판매_대금에_합친_보증금은_늦게_온_몰수와_반환_요청을_건너뛴다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        payWithWallet(orderId, buyerId, List.of(line(sellerId, 99_000)));
        AuctionDeposit deposit = holdDeposit(buyerId);
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // when
        auctionDepositForfeitService.forfeit(deposit.getBidId());
        auctionDepositRefundService.refund(deposit.getBidId());

        // then
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.APPLIED);
        assertThat(balanceOf(buyerId)).isZero();
    }

    @Test
    void 보증금을_이미_돌려받은_2위의_주문은_결제액만_정산한다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(100_000);
        PaymentLineFixture won = line(sellerId, 100_000);
        payWithWallet(orderId, buyerId, List.of(won));
        AuctionDeposit deposit = holdDeposit(buyerId);
        auctionDepositRefundService.refund(deposit.getBidId());

        // when
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // then
        assertThat(grossAmounts(won)).containsExactly(100_000L);
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.REFUNDED);
    }

    @Test
    void 다른_사람이_건_보증금은_합치지_않는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture won = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(won));
        AuctionDeposit otherDeposit = holdDeposit(UUID.randomUUID());

        // when
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // then
        assertThat(grossAmounts(won)).containsExactly(99_000L);
        assertThat(statusOf(otherDeposit)).isEqualTo(AuctionDepositStatus.HELD);
    }

    @Test
    void 일반_주문은_결제액만_정산한다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture bought = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(bought));
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        consumer.listen(purchaseConfirmedEvent("""
                , "auctionId": null, "buyerMemberId": "%s"
                """.formatted(buyerId)));

        // then
        assertThat(grossAmounts(bought)).containsExactly(99_000L);
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.HELD);
    }

    @Test
    void 경매_ID가_없는_옛_메시지는_결제액만_정산한다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture won = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(won));
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        consumer.listen(purchaseConfirmedEvent(""));

        // then
        assertThat(grossAmounts(won)).containsExactly(99_000L);
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.HELD);
    }

    @Test
    void 이미_환불된_에스크로면_보증금을_건드리지_않는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture won = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(won));
        AuctionDeposit deposit = holdDeposit(buyerId);
        Escrow escrow = escrowOf(orderId, won.orderItemId());
        escrow.refund(new Money(99_000), FIXED_AT);
        escrowRepository.save(escrow);

        // when
        consumer.listen(auctionPurchaseConfirmedEvent(buyerId));

        // then
        assertThat(grossAmounts(won)).isEmpty();
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(escrowAmount(orderId, won.orderItemId())).isZero();
    }

    @Test
    void 환불이_에스크로를_잠그고_있으면_끝난_뒤의_상태를_보고_보증금을_건드리지_않는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(99_000);
        PaymentLineFixture won = line(sellerId, 99_000);
        payWithWallet(orderId, buyerId, List.of(won));
        AuctionDeposit deposit = holdDeposit(buyerId);
        String event = auctionPurchaseConfirmedEvent(buyerId);

        // when
        CompletableFuture<Void> confirmation = transactionTemplate.execute(status -> {
            Escrow locked = escrowRepository.lockAllByOrderId(orderId).getFirst();
            CompletableFuture<Void> concurrent = CompletableFuture.runAsync(() -> consumer.listen(event));
            waitUntilBlockedOrDone(concurrent);
            locked.refund(new Money(99_000), FIXED_AT);
            return concurrent;
        });
        confirmation.get(10, TimeUnit.SECONDS);

        // then
        assertThat(escrowOf(orderId, won.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(grossAmounts(won)).isEmpty();
    }

    private void waitUntilBlockedOrDone(CompletableFuture<Void> concurrent) {
        CompletableFuture.anyOf(concurrent, CompletableFuture.runAsync(
                () -> { },
                CompletableFuture.delayedExecutor(2, TimeUnit.SECONDS))).join();
    }

    private AuctionDeposit holdDeposit(UUID bidderId) {
        return auctionDepositRepository.save(AuctionDeposit.hold(UUID.randomUUID(),
                                                                 UUID.randomUUID(),
                                                                 auctionId,
                                                                 bidderId,
                                                                 new Money(11_000),
                                                                 UUID.randomUUID(),
                                                                 FIXED_AT));
    }

    private AuctionDepositStatus statusOf(AuctionDeposit deposit) {
        return auctionDepositRepository.findById(deposit.getId()).orElseThrow().getStatus();
    }

    private List<Long> grossAmounts(PaymentLineFixture paid) {
        return jdbcTemplate.queryForList(
                """
                SELECT (payload::json -> 'payload' ->> 'grossAmount')::bigint FROM payment.outbox_events
                WHERE event_type = ? AND aggregate_id = ?
                """,
                Long.class,
                SETTLEMENT_CANDIDATE_CREATED,
                escrowOf(orderId, paid.orderItemId()).getId().toString());
    }

    private String auctionPurchaseConfirmedEvent(UUID buyerId) {
        return purchaseConfirmedEvent("""
                , "auctionId": "%s", "buyerMemberId": "%s"
                """.formatted(auctionId, buyerId));
    }

    private String purchaseConfirmedEvent(String auctionFields) {
        return """
                {
                  "eventId": "%s",
                  "eventType": "ORDER_PURCHASE_CONFIRMED",
                  "source": "order-service",
                  "aggregateId": "%s",
                  "recipientId": "%s",
                  "occurredAt": "2026-01-01T03:00:00Z",
                  "traceId": "%s",
                  "payload": {
                    "orderId": "%s",
                    "sellerMemberId": "%s",
                    "confirmedAt": "2026-01-01T03:00:00Z",
                    "confirmationType": "MANUAL"%s
                  }
                }
                """.formatted(UUID.randomUUID(), orderId, sellerId, UUID.randomUUID(),
                orderId, sellerId, auctionFields);
    }
}
