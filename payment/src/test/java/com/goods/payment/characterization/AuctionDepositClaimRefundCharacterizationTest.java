package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.application.service.AuctionDepositRefundService;
import com.goods.payment.application.service.PaymentRefundService;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.enumtype.AuctionDepositStatus;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.model.TossPaymentCancel;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.service.OrderPaymentValidationData;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.TossPaymentCancellation;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

class AuctionDepositClaimRefundCharacterizationTest extends PaymentCharacterizationTest {

    private static final String PAYMENT_KEY = "test-payment-key";
    private static final long PAID_AMOUNT = 99_000;
    private static final long DEPOSIT_AMOUNT = 11_000;

    @Autowired
    private PaymentRefundService paymentRefundService;

    @Autowired
    private AuctionDepositRefundService auctionDepositRefundService;

    @Autowired
    private AuctionDepositRepository auctionDepositRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private final UUID sellerId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID auctionId = UUID.randomUUID();
    private final PaymentLineFixture won = line(sellerId, PAID_AMOUNT);

    @Test
    void 지갑_결제를_발송_전에_취소하면_결제액만_돌려주고_보증금은_몰수한다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        ResultActions response = cancel(buyerId, UUID.randomUUID(), forfeitFields());

        // then
        response.andExpect(jsonPath("$.data.totalRefundAmount").value(PAID_AMOUNT));
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.FORFEITED);
        assertThat(forfeitureReasons(deposit)).containsExactly("CANCELED_AFTER_PAYMENT");
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT);
        assertThat(refundResultAmount()).isEqualTo(PAID_AMOUNT);
    }

    @Test
    void 카드_결제를_발송_전에_취소하면_보증금을_몰수한다() throws Exception {
        // given
        UUID buyerId = paidWithCard();
        AuctionDeposit deposit = holdDeposit(buyerId);
        tossCancels();

        // when
        cancel(buyerId, UUID.randomUUID(), forfeitFields());

        // then
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.FORFEITED);
        assertThat(forfeitureReasons(deposit)).containsExactly("CANCELED_AFTER_PAYMENT");
        assertThat(balanceOf(buyerId)).isZero();
        assertThat(refundResultAmount()).isEqualTo(PAID_AMOUNT);
    }

    @Test
    void 지갑_결제를_반품하면_결제액과_보증금이_구매자_지갑으로_돌아온다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        ResultActions response = confirmReturn(UUID.randomUUID(), returnFields());

        // then
        response.andExpect(jsonPath("$.data.totalRefundAmount").value(PAID_AMOUNT));
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT + DEPOSIT_AMOUNT);
        assertThat(refundResultAmount()).isEqualTo(PAID_AMOUNT);
    }

    @Test
    void 카드_결제를_반품하면_보증금은_구매자_지갑으로_돌아온다() throws Exception {
        // given
        UUID buyerId = paidWithCard();
        AuctionDeposit deposit = holdDeposit(buyerId);
        tossCancels();

        // when
        confirmReturn(UUID.randomUUID(), returnFields());

        // then
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(balanceOf(buyerId)).isEqualTo(DEPOSIT_AMOUNT);
        assertThat(forfeitureReasons(deposit)).isEmpty();
    }

    @Test
    void 카드_취소가_거절되면_보증금은_그대로_둔다() throws Exception {
        // given
        UUID buyerId = paidWithCard();
        AuctionDeposit deposit = holdDeposit(buyerId);
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayRejectedException("거절", new RuntimeException()));

        // when
        cancel(buyerId, UUID.randomUUID(), forfeitFields());

        // then
        assertThat(refundStatus()).isEqualTo("FAILED");
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(forfeitureReasons(deposit)).isEmpty();
    }

    @Test
    void 결과를_모르는_카드_취소는_보증금을_두었다가_복구로_완료될_때_몰수한다() throws Exception {
        // given
        UUID buyerId = paidWithCard();
        AuctionDeposit deposit = holdDeposit(buyerId);
        tossCancelTimesOut();
        cancel(buyerId, UUID.randomUUID(), forfeitFields());
        AuctionDepositStatus statusWhileProcessing = statusOf(deposit);
        tossShowsCanceled();

        // when
        paymentRefundService.recoverProcessingRefund(refundId());

        // then
        assertThat(statusWhileProcessing).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.FORFEITED);
        assertThat(forfeitureReasons(deposit)).containsExactly("CANCELED_AFTER_PAYMENT");
    }

    @Test
    void 결과를_모르는_카드_반품_환불은_복구로_완료될_때_보증금을_돌려준다() throws Exception {
        // given
        UUID buyerId = paidWithCard();
        AuctionDeposit deposit = holdDeposit(buyerId);
        tossCancelTimesOut();
        confirmReturn(UUID.randomUUID(), returnFields());
        long balanceWhileProcessing = balanceOf(buyerId);
        tossShowsCanceled();

        // when
        paymentRefundService.recoverProcessingRefund(refundId());

        // then
        assertThat(balanceWhileProcessing).isZero();
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(balanceOf(buyerId)).isEqualTo(DEPOSIT_AMOUNT);
    }

    @Test
    void 같은_취소_요청이_다시_와도_보증금은_한_번만_몰수한다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit deposit = holdDeposit(buyerId);
        UUID requestId = UUID.randomUUID();
        cancel(buyerId, requestId, forfeitFields());

        // when
        ResultActions repeated = cancel(buyerId, requestId, forfeitFields());

        // then
        repeated.andExpect(status().isOk());
        assertThat(forfeitureReasons(deposit)).hasSize(1);
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT);
    }

    @Test
    void 같은_반품_환불_요청이_다시_와도_보증금은_한_번만_돌려준다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        holdDeposit(buyerId);
        UUID requestId = UUID.randomUUID();
        confirmReturn(requestId, returnFields());

        // when
        ResultActions repeated = confirmReturn(requestId, returnFields());

        // then
        repeated.andExpect(status().isOk());
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT + DEPOSIT_AMOUNT);
    }

    @Test
    void 보증금을_이미_돌려받은_2위의_주문은_결제액만_환불한다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit deposit = holdDeposit(buyerId);
        auctionDepositRefundService.refund(deposit.getBidId());

        // when
        cancel(buyerId, UUID.randomUUID(), forfeitFields());

        // then
        assertThat(refundStatus()).isEqualTo("SUCCEEDED");
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(forfeitureReasons(deposit)).isEmpty();
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT + DEPOSIT_AMOUNT);
    }

    @Test
    void 다른_사람이_건_보증금은_몰수하지_않는다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit otherDeposit = holdDeposit(UUID.randomUUID());

        // when
        cancel(buyerId, UUID.randomUUID(), forfeitFields());

        // then
        assertThat(refundStatus()).isEqualTo("SUCCEEDED");
        assertThat(statusOf(otherDeposit)).isEqualTo(AuctionDepositStatus.HELD);
    }

    @Test
    void 보증금_처리_방법이_없는_환불은_보증금을_그대로_둔다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        cancel(buyerId, UUID.randomUUID(), "");

        // then
        assertThat(refundStatus()).isEqualTo("SUCCEEDED");
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ", \"auctionId\": \"00000000-0000-0000-0000-000000000001\"",
            ", \"auctionDepositHandling\": \"FORFEIT\""
    })
    void 경매_ID와_처리_방법_중_하나만_있으면_취소를_거절한다(String onlyOneField) throws Exception {
        // given
        UUID buyerId = paidWithWallet();

        // when
        ResultActions response = cancel(buyerId, UUID.randomUUID(), onlyOneField);

        // then
        response.andExpect(status().isBadRequest());
        assertThat(balanceOf(buyerId)).isZero();
        assertThat(escrowOf(orderId, won.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 경매_ID만_있는_반품_환불은_거절한다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();

        // when
        ResultActions response = confirmReturn(UUID.randomUUID(), ", \"auctionId\": \"%s\"".formatted(auctionId));

        // then
        response.andExpect(status().isBadRequest());
        assertThat(balanceOf(buyerId)).isZero();
    }

    @Test
    void 지갑_환불은_보증금을_지갑보다_먼저_잠근다() throws Exception {
        // given
        UUID buyerId = paidWithWallet();
        AuctionDeposit deposit = holdDeposit(buyerId);

        // when
        CompletableFuture<ResultActions> refund = transactionTemplate.execute(status -> {
            auctionDepositRepository.findHeldByAuctionIdForUpdate(auctionId);
            CompletableFuture<ResultActions> concurrent = CompletableFuture.supplyAsync(this::confirmReturnQuietly);
            waitUntilBlockedOrDone(concurrent);
            walletRepository.findByMemberIdForUpdate(buyerId);
            return concurrent;
        });
        refund.get(10, TimeUnit.SECONDS).andExpect(status().isOk());

        // then
        assertThat(statusOf(deposit)).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(balanceOf(buyerId)).isEqualTo(PAID_AMOUNT + DEPOSIT_AMOUNT);
    }

    private ResultActions confirmReturnQuietly() {
        try {
            return confirmReturn(UUID.randomUUID(), returnFields());
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void waitUntilBlockedOrDone(CompletableFuture<?> concurrent) {
        CompletableFuture.anyOf(concurrent, CompletableFuture.runAsync(
                () -> { },
                CompletableFuture.delayedExecutor(2, TimeUnit.SECONDS))).join();
    }

    private UUID paidWithWallet() throws Exception {
        UUID buyerId = memberWithBalance(PAID_AMOUNT);
        payWithWallet(orderId, buyerId, List.of(won));
        return buyerId;
    }

    private UUID paidWithCard() throws Exception {
        UUID buyerId = memberWithBalance(0);
        given(orderPaymentValidationGateway.validate(eq(orderId), eq(buyerId), anyLong()))
                .willReturn(new OrderPaymentValidationData(List.of(
                        new OrderPaymentValidationItemData(won.orderItemId(), sellerId, PAID_AMOUNT))));
        given(tossPaymentGateway.confirm(eq(PAYMENT_KEY), eq(orderId.toString()), anyLong()))
                .willReturn(new TossPaymentConfirmation(
                        PAYMENT_KEY, orderId.toString(), PAID_AMOUNT, FIXED_AT, "카드", null, "신한", "{}"));
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": "%s", "paymentKey": "%s", "amount": %d}
                                """.formatted(orderId, PAYMENT_KEY, PAID_AMOUNT)))
                .andExpect(status().isOk());
        return buyerId;
    }

    private void tossCancels() {
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willReturn(new TossPaymentCancellation(PAYMENT_KEY, PAID_AMOUNT, FIXED_AT, "{}"));
    }

    private void tossCancelTimesOut() {
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayException("시간 초과"));
    }

    private void tossShowsCanceled() {
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(new TossPayment(
                PAYMENT_KEY, "DONE", null, 0, null, null, null,
                List.of(new TossPaymentCancel(PAID_AMOUNT, FIXED_AT, "tx-1", "DONE")), "{}"));
    }

    private String forfeitFields() {
        return ", \"auctionId\": \"%s\", \"auctionDepositHandling\": \"FORFEIT\"".formatted(auctionId);
    }

    private String returnFields() {
        return ", \"auctionId\": \"%s\", \"auctionDepositHandling\": \"REFUND\"".formatted(auctionId);
    }

    private ResultActions cancel(UUID buyerId,
                                 UUID requestId,
                                 String depositFields) throws Exception
    {
        return mockMvc.perform(post("/internal/payments/cancellations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "orderId": "%s",
                          "buyerMemberId": "%s",
                          "orderCancelRequestId": "%s",
                          "refundType": "FULL",
                          "reason": "단순 변심",
                          "items": [{"orderItemId": "%s", "refundAmount": %d}]%s
                        }
                        """.formatted(orderId, buyerId, requestId, won.orderItemId(), PAID_AMOUNT, depositFields)));
    }

    private ResultActions confirmReturn(UUID requestId, String depositFields) throws Exception {
        return mockMvc.perform(post("/internal/payments/seller/refunds/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "orderId": "%s",
                          "sellerMemberId": "%s",
                          "orderCancelRequestId": "%s",
                          "refundType": "FULL",
                          "reason": "반품",
                          "items": [{"orderItemId": "%s"}]%s
                        }
                        """.formatted(orderId, sellerId, requestId, won.orderItemId(), depositFields)));
    }

    private AuctionDeposit holdDeposit(UUID bidderId) {
        return auctionDepositRepository.save(AuctionDeposit.hold(UUID.randomUUID(),
                                                                 UUID.randomUUID(),
                                                                 auctionId,
                                                                 bidderId,
                                                                 new Money(DEPOSIT_AMOUNT),
                                                                 UUID.randomUUID(),
                                                                 FIXED_AT));
    }

    private AuctionDepositStatus statusOf(AuctionDeposit deposit) {
        return auctionDepositRepository.findById(deposit.getId()).orElseThrow().getStatus();
    }

    private List<String> forfeitureReasons(AuctionDeposit deposit) {
        return jdbcTemplate.queryForList(
                "select reason from payment.auction_deposit_forfeiture where auction_deposit_id = ?",
                String.class, deposit.getId());
    }

    private String refundStatus() {
        return jdbcTemplate.queryForObject(
                "select refund_status from payment.payment_refund where order_id = ?", String.class, orderId);
    }

    private UUID refundId() {
        return jdbcTemplate.queryForObject(
                "select refund_id from payment.payment_refund where order_id = ?", UUID.class, orderId);
    }

    private long refundResultAmount() {
        return jdbcTemplate.queryForObject("""
                SELECT (payload::json -> 'payload' ->> 'totalRefundAmount')::bigint FROM payment.outbox_events
                WHERE event_type = 'ORDER_REFUND_RESULT' AND aggregate_id = ?
                """, Long.class, orderId.toString());
    }
}
