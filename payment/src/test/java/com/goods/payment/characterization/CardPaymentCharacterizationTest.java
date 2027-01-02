package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.common.exception.OrderNotPayableException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.application.service.CardPaymentRecoveryScheduler;
import com.goods.payment.application.service.PaymentRefundService;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.model.TossPaymentCancel;
import com.goods.payment.domain.service.OrderPaymentValidationData;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.TossPaymentCancellation;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class CardPaymentCharacterizationTest extends PaymentCharacterizationTest {

    private static final String PAYMENT_KEY = "test-payment-key";

    @Autowired
    private PaymentRefundService paymentRefundService;

    @Autowired
    private CardPaymentRecoveryScheduler cardPaymentRecoveryScheduler;

    @Test
    void 카드_승인이_성공하면_항목마다_판매자_몫이_보관되고_카드_결제로_조회된다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture first = line(22_000);
        PaymentLineFixture second = line(28_000);
        orderValidatesAs(orderId, buyerId, List.of(first, second));
        tossApproves(orderId, 50_000);

        // when
        confirmCard(orderId, buyerId, 50_000);

        // then
        assertThat(escrowAmount(orderId, first.orderItemId())).isEqualTo(22_000);
        assertThat(escrowAmount(orderId, second.orderItemId())).isEqualTo(28_000);
        assertThat(escrowsOf(orderId)).allMatch(escrow -> escrow.getEscrowStatus() == EscrowStatus.HELD);
        mockMvc.perform(asMember(get("/api/payments/orders/{orderId}", orderId), buyerId, "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.data.totalAmount").value(50_000));
    }

    @Test
    void 카드_승인이_실패하면_판매자_몫이_보관되지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayException("승인 거절"));

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(escrowsOf(orderId)).isEmpty();
    }

    @Test
    void 토스가_승인을_거절하면_카드_거래는_실패로_남고_실패_이벤트를_발행하며_응답_원문을_기록한다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayRejectedException(
                        "승인 거절", 400, "{\"code\":\"REJECT_CARD_COMPANY\"}", new RuntimeException()));

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("FAILED");
        verify(cardConfirmResultEventPublisher).publishConfirmFailed(eq(orderId), anyString());
        assertThat(pgRecordStatusesOf(orderId)).containsExactly(400);
    }

    @Test
    void 토스_승인_결과를_알_수_없으면_카드_거래는_대기로_남고_이벤트를_발행하지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayException("시간 초과"));

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
        assertThat(pendingPaymentKeysOf(orderId)).containsExactly(PAYMENT_KEY);
        verify(cardConfirmResultEventPublisher, never()).publishConfirmFailed(any(), anyString());
        verify(cardConfirmResultEventPublisher, never()).publishConfirmSucceeded(any(), any());
    }

    @Test
    void 토스_승인_호출은_트랜잭션_밖에서_일어나고_그_동안_카드_거래는_대기로_저장되어_있다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        AtomicBoolean transactionActive = new AtomicBoolean(true);
        AtomicReference<List<String>> statusesDuringCall = new AtomicReference<>();
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong())).willAnswer(invocation -> {
            transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());
            statusesDuringCall.set(cardTransactionStatusesOf(orderId));
            return new TossPaymentConfirmation(
                    PAYMENT_KEY, orderId.toString(), 50_000, FIXED_AT, "카드", null, "신한", "{}");
        });

        // when
        confirmCard(orderId, buyerId, 50_000);

        // then
        assertThat(transactionActive).isFalse();
        assertThat(statusesDuringCall.get()).containsExactly("PENDING");
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("SUCCESS");
        assertThat(pgRecordStatusesOf(orderId)).containsExactly(200);
        verify(cardConfirmResultEventPublisher).publishConfirmSucceeded(orderId, FIXED_AT);
    }

    @Test
    void 토스가_승인했지만_금액이_다르면_카드_거래는_대기로_남고_이벤트를_발행하지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        tossApproves(orderId, 40_000);

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
        assertThat(escrowsOf(orderId)).isEmpty();
        assertThat(pgRecordStatusesOf(orderId)).containsExactly(200);
        verify(cardConfirmResultEventPublisher, never()).publishConfirmSucceeded(any(), any());
    }

    @Test
    void 이미_승인된_주문을_다시_보내면_토스를_다시_호출하지_않고_기존_결과를_돌려준다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        tossApproves(orderId, 50_000);
        confirmCard(orderId, buyerId, 50_000);

        // when
        confirmCard(orderId, buyerId, 50_000);

        // then
        verify(tossPaymentGateway, times(1)).confirm(anyString(), anyString(), anyLong());
        verify(cardConfirmResultEventPublisher, times(1)).publishConfirmSucceeded(orderId, FIXED_AT);
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("SUCCESS");
    }

    @Test
    void 결과를_모르는_채_대기인_주문을_다시_보내면_충돌로_거절하고_토스를_호출하지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayException("시간 초과"));
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // when, then
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cardConfirmBody(orderId, 50_000)))
                .andExpect(status().isConflict());
        verify(tossPaymentGateway, times(1)).confirm(anyString(), anyString(), anyLong());
        verify(cardConfirmResultEventPublisher, never()).publishConfirmFailed(any(), anyString());
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
    }

    @Test
    void 토스가_거절해_실패한_주문은_다시_승인을_시도할_수_있다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayRejectedException(
                        "승인 거절", 400, "{\"code\":\"REJECT_CARD_COMPANY\"}", new RuntimeException()));
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));
        doReturn(new TossPaymentConfirmation(
                PAYMENT_KEY, orderId.toString(), 50_000, FIXED_AT, "카드", null, "신한", "{}"))
                .when(tossPaymentGateway).confirm(anyString(), anyString(), anyLong());

        // when
        confirmCard(orderId, buyerId, 50_000);

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactlyInAnyOrder("FAILED", "SUCCESS");
    }

    @Test
    void 멈춘_대기_결제는_토스에서_승인됐으면_승인으로_마무리하고_성공_이벤트를_발행한다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture line = line(50_000);
        stuckPendingPayment(orderId, buyerId, 50_000);
        orderValidatesAs(orderId, buyerId, List.of(line));
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(approvedTossPayment(orderId, 50_000));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("SUCCESS");
        assertThat(escrowAmount(orderId, line.orderItemId())).isEqualTo(50_000);
        assertThat(pgRecordStatusesOf(orderId)).containsExactly(200);
        verify(cardConfirmResultEventPublisher).publishConfirmSucceeded(orderId, FIXED_AT);
    }

    @Test
    void 멈춘_대기_결제가_토스에서_승인됐지만_주문을_결제할_수_없으면_토스_결제를_전액_취소한다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID groupId = stuckPendingPayment(orderId, buyerId, 50_000);
        orderIsNotPayable();
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(approvedTossPayment(orderId, 50_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willReturn(new TossPaymentCancellation(PAYMENT_KEY, 50_000, FIXED_AT, "{}"));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        verify(tossPaymentGateway).cancel(eq(PAYMENT_KEY), anyString(), eq(50_000L), eq(groupId));
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("FAILED");
        assertThat(escrowsOf(orderId)).isEmpty();
        verify(cardConfirmResultEventPublisher).publishApprovalCanceled(eq(orderId), eq(FIXED_AT), anyString());
        verify(cardConfirmResultEventPublisher, never()).publishConfirmSucceeded(any(), any());
    }

    @Test
    void 주문_서비스가_응답하지_않으면_멈춘_대기_결제를_취소하지_않고_대기로_남긴다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        given(orderPaymentValidationGateway.validate(any(), any(), anyLong()))
                .willThrow(new InvalidCardPaymentRequestException("주문 서비스 호출 실패"));
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(approvedTossPayment(orderId, 50_000));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        verify(tossPaymentGateway, never()).cancel(anyString(), anyString(), anyLong(), any());
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
    }

    @Test
    void 토스_취소_결과를_모르면_멈춘_대기_결제를_대기로_남긴다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        orderIsNotPayable();
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(approvedTossPayment(orderId, 50_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayException("시간 초과"));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
        verify(cardConfirmResultEventPublisher, never()).publishApprovalCanceled(any(), any(), anyString());
    }

    @Test
    void 토스에서_이미_취소된_대기_결제는_다시_취소하지_않고_실패로_마무리한다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(canceledTossPayment(orderId, 50_000));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        verify(tossPaymentGateway, never()).cancel(anyString(), anyString(), anyLong(), any());
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("FAILED");
        verify(cardConfirmResultEventPublisher).publishApprovalCanceled(eq(orderId), eq(FIXED_AT), anyString());
    }

    @Test
    void 다른_주문의_토스_결제는_취소하지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        orderIsNotPayable();
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(approvedTossPayment(UUID.randomUUID(), 50_000));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        verify(tossPaymentGateway, never()).cancel(anyString(), anyString(), anyLong(), any());
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
    }

    @Test
    void 멈춘_대기_결제는_토스에서_만료됐으면_실패로_돌리고_실패_이벤트를_발행한다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(tossPayment("EXPIRED", List.of()));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("FAILED");
        assertThat(escrowsOf(orderId)).isEmpty();
        assertThat(pgRecordStatusesOf(orderId)).containsExactly(200);
        verify(cardConfirmResultEventPublisher).publishConfirmFailed(eq(orderId), anyString());
    }

    @Test
    void 멈춘_대기_결제는_토스_상태가_확정되지_않았으면_대기로_남는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(tossPayment("IN_PROGRESS", List.of()));

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
        assertThat(pgRecordStatusesOf(orderId)).isEmpty();
        verify(cardConfirmResultEventPublisher, never()).publishConfirmFailed(any(), anyString());
        verify(cardConfirmResultEventPublisher, never()).publishConfirmSucceeded(any(), any());
    }

    @Test
    void 카드_결제를_한_항목만_취소하면_그_금액만큼_카드를_취소하고_그_항목의_판매자_몫만_환불된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        PaymentLineFixture kept = line(28_000);
        orderValidatesAs(orderId, buyerId, List.of(canceled, kept));
        tossApproves(orderId, 50_000);
        confirmCard(orderId, buyerId, 50_000);
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willReturn(new TossPaymentCancellation(PAYMENT_KEY, 22_000L, FIXED_AT, "{}"));

        // when
        mockMvc.perform(post("/internal/payments/cancellations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s",
                                  "buyerMemberId": "%s",
                                  "orderCancelRequestId": "%s",
                                  "refundType": "PARTIAL",
                                  "reason": "단순 변심",
                                  "items": [{"orderItemId": "%s", "refundAmount": 22000}]
                                }
                                """.formatted(orderId, buyerId, UUID.randomUUID(), canceled.orderItemId())))
                .andExpect(status().isOk());

        // then
        verify(tossPaymentGateway).cancel(eq(PAYMENT_KEY), anyString(), eq(22_000L), any());
        assertThat(balanceOf(buyerId)).isEqualTo(0);
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(escrowAmount(orderId, kept.orderItemId())).isEqualTo(28_000);
    }

    @Test
    void 카드_취소_호출은_트랜잭션_밖에서_일어나고_그_동안_에스크로는_처리_중이다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        PaymentLineFixture kept = line(28_000);
        paidByCard(orderId, buyerId, canceled, kept);
        AtomicBoolean transactionActive = new AtomicBoolean(true);
        AtomicReference<EscrowStatus> escrowStatusDuringCall = new AtomicReference<>();
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any())).willAnswer(invocation -> {
            transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());
            escrowStatusDuringCall.set(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus());
            return new TossPaymentCancellation(PAYMENT_KEY, 22_000L, FIXED_AT, "{}");
        });

        // when
        cancel(orderId, buyerId, canceled, 22_000);

        // then
        assertThat(transactionActive).isFalse();
        assertThat(escrowStatusDuringCall.get()).isEqualTo(EscrowStatus.PROCESSING);
        assertThat(refundStatusOf(orderId)).isEqualTo("SUCCEEDED");
    }

    @Test
    void 토스가_취소를_거절하면_환불은_실패하고_에스크로는_보관으로_돌아온다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayRejectedException("거절", new RuntimeException()));

        // when
        cancel(orderId, buyerId, canceled, 22_000);

        // then
        assertThat(refundStatusOf(orderId)).isEqualTo("FAILED");
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(refundResultStatus(orderId)).isEqualTo("FAILED");
    }

    @Test
    void 토스_취소_결과를_알_수_없으면_환불과_에스크로는_처리_중으로_남는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayException("시간 초과"));

        // when
        cancel(orderId, buyerId, canceled, 22_000);

        // then
        assertThat(refundStatusOf(orderId)).isEqualTo("PROCESSING");
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
        assertThat(outboxCount("ORDER_REFUND_RESULT", orderId.toString())).isZero();
    }

    @Test
    void 카드를_취소한_뒤_완료_처리가_실패하면_환불과_에스크로는_처리_중으로_남는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willReturn(new TossPaymentCancellation(PAYMENT_KEY, 10_000L, FIXED_AT, "{}"));

        // when
        cancel(orderId, buyerId, canceled, 22_000);

        // then
        assertThat(refundStatusOf(orderId)).isEqualTo("PROCESSING");
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
        assertThat(balanceOf(buyerId)).isEqualTo(0);
    }

    @Test
    void 환불이_처리_중인_항목을_다시_취소하면_예외로_거절된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayException("시간 초과"));
        cancel(orderId, buyerId, canceled, 22_000);

        // when, then
        mockMvc.perform(cancelRequest(orderId, buyerId, UUID.randomUUID(), canceled, 22_000))
                .andExpect(status().is4xxClientError());
        verify(tossPaymentGateway, times(1)).cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any());
    }

    @Test
    void 같은_요청을_다시_보내면_카드를_다시_취소하지_않고_기존_결과를_돌려준다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willReturn(new TossPaymentCancellation(PAYMENT_KEY, 22_000L, FIXED_AT, "{}"));
        UUID requestId = UUID.randomUUID();
        mockMvc.perform(cancelRequest(orderId, buyerId, requestId, canceled, 22_000)).andExpect(status().isOk());

        // when
        mockMvc.perform(cancelRequest(orderId, buyerId, requestId, canceled, 22_000)).andExpect(status().isOk());

        // then
        verify(tossPaymentGateway, times(1)).cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any());
    }

    @Test
    void 처리_중으로_멈춘_환불은_토스에서_이미_취소됐으면_성공으로_마무리된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        stuckAsProcessing(orderId, buyerId, canceled, 22_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(tossPaymentCanceled(22_000));

        // when
        paymentRefundService.recoverProcessingRefund(refundIdOf(orderId));

        // then
        assertThat(refundStatusOf(orderId)).isEqualTo("SUCCEEDED");
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(refundResultStatus(orderId)).isEqualTo("SUCCESS");
    }

    @Test
    void 처리_중으로_멈춘_환불은_토스에서_취소되지_않았으면_실패로_돌리고_에스크로를_보관으로_되돌린다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        stuckAsProcessing(orderId, buyerId, canceled, 22_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(tossPayment("DONE", List.of()));

        // when
        paymentRefundService.recoverProcessingRefund(refundIdOf(orderId));

        // then
        assertThat(refundStatusOf(orderId)).isEqualTo("FAILED");
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(refundResultStatus(orderId)).isEqualTo("FAILED");
    }

    @Test
    void 토스_조회가_실패하면_멈춘_환불은_처리_중으로_남는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        paidByCard(orderId, buyerId, canceled, line(28_000));
        stuckAsProcessing(orderId, buyerId, canceled, 22_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willThrow(new PaymentGatewayException("조회 실패"));

        // when, then
        assertThatThrownBy(() -> paymentRefundService.recoverProcessingRefund(refundIdOf(orderId)))
                .isInstanceOf(PaymentGatewayException.class);
        assertThat(refundStatusOf(orderId)).isEqualTo("PROCESSING");
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
    }

    @Test
    void 승인_성공_메시지_저장이_실패하면_카드_거래는_대기로_남고_판매자_몫이_보관되지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        tossApproves(orderId, 50_000);
        willThrow(new IllegalStateException("저장 실패"))
                .given(cardConfirmResultEventPublisher).publishConfirmSucceeded(orderId, FIXED_AT);

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
        assertThat(escrowsOf(orderId)).isEmpty();
    }

    @Test
    void 승인_성공_메시지는_결제를_반영하는_트랜잭션_안에서_저장한다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        tossApproves(orderId, 50_000);
        AtomicBoolean transactionActive = new AtomicBoolean(false);
        willAnswer(invocation -> {
            transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        }).given(cardConfirmResultEventPublisher).publishConfirmSucceeded(orderId, FIXED_AT);

        // when
        confirmCard(orderId, buyerId, 50_000);

        // then
        assertThat(transactionActive).isTrue();
    }

    @Test
    void 토스_거절_메시지_저장이_실패하면_카드_거래는_대기로_남는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayRejectedException(
                        "승인 거절", 400, "{\"code\":\"REJECT_CARD_COMPANY\"}", new RuntimeException()));
        willThrow(new IllegalStateException("저장 실패"))
                .given(cardConfirmResultEventPublisher).publishConfirmFailed(eq(orderId), anyString());

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
    }

    @Test
    void 승인_취소_메시지_저장이_실패하면_대기_결제는_대기로_남는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(canceledTossPayment(orderId, 50_000));
        willThrow(new IllegalStateException("저장 실패"))
                .given(cardConfirmResultEventPublisher).publishApprovalCanceled(eq(orderId), eq(FIXED_AT), anyString());

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
    }

    @Test
    void 미승인_실패_메시지_저장이_실패하면_대기_결제는_대기로_남는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        stuckPendingPayment(orderId, buyerId, 50_000);
        given(tossPaymentGateway.findPayment(PAYMENT_KEY)).willReturn(tossPayment("EXPIRED", List.of()));
        willThrow(new IllegalStateException("저장 실패"))
                .given(cardConfirmResultEventPublisher).publishConfirmFailed(eq(orderId), anyString());

        // when
        cardPaymentRecoveryScheduler.recoverStuckPayments();

        // then
        assertThat(cardTransactionStatusesOf(orderId)).containsExactly("PENDING");
    }

    private List<String> cardTransactionStatusesOf(UUID orderId) {
        return jdbcTemplate.queryForList(
                "select transaction_status from payment.card_transaction where pg_order_id = ?",
                String.class, orderId.toString());
    }

    private List<String> pendingPaymentKeysOf(UUID orderId) {
        return jdbcTemplate.queryForList(
                "select pg_payment_key from payment.card_transaction where pg_order_id = ?",
                String.class, orderId.toString());
    }

    private List<Integer> pgRecordStatusesOf(UUID orderId) {
        return jdbcTemplate.queryForList(
                "select http_status from payment.pg_payment_record where order_id = ?",
                Integer.class, orderId.toString());
    }

    private void stuckAsProcessing(UUID orderId, UUID buyerId, PaymentLineFixture line, long amount) throws Exception {
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willThrow(new PaymentGatewayException("시간 초과"));
        cancel(orderId, buyerId, line, amount);
    }

    private TossPayment tossPaymentCanceled(long amount) {
        return tossPayment("DONE", List.of(new TossPaymentCancel(amount, FIXED_AT, "tx-1", "DONE")));
    }

    private TossPayment tossPayment(String status, List<TossPaymentCancel> cancels) {
        return new TossPayment(PAYMENT_KEY, status, null, 0, null, null, null, cancels, "{}");
    }

    private TossPayment approvedTossPayment(UUID orderId, long amount) {
        return new TossPayment(PAYMENT_KEY, "DONE", orderId.toString(), amount, FIXED_AT, "카드", null, List.of(), "{\"status\":\"DONE\"}");
    }

    private TossPayment canceledTossPayment(UUID orderId, long amount) {
        return new TossPayment(
                PAYMENT_KEY, "CANCELED", orderId.toString(), amount, FIXED_AT, "카드", null,
                List.of(new TossPaymentCancel(amount, FIXED_AT, "tx-1", "DONE")), "{}");
    }

    private void orderIsNotPayable() {
        given(orderPaymentValidationGateway.validate(any(), any(), anyLong()))
                .willThrow(new OrderNotPayableException("결제 기한이 지났습니다.", new RuntimeException()));
    }

    private UUID stuckPendingPayment(UUID orderId, UUID buyerId, long amount) throws Exception {
        orderValidatesAs(orderId, buyerId, List.of(line(amount)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayException("시간 초과"));
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, amount)));
        jdbcTemplate.update(
                "update payment.card_transaction set requested_at = requested_at - interval '2 hours' where pg_order_id = ?",
                orderId.toString());
        return jdbcTemplate.queryForObject(
                "select transaction_group_id from payment.card_transaction where pg_order_id = ?",
                UUID.class, orderId.toString());
    }

    private UUID refundIdOf(UUID orderId) {
        return jdbcTemplate.queryForObject(
                "select refund_id from payment.payment_refund where order_id = ?", UUID.class, orderId);
    }

    private void paidByCard(UUID orderId, UUID buyerId, PaymentLineFixture first, PaymentLineFixture second) throws Exception {
        orderValidatesAs(orderId, buyerId, List.of(first, second));
        tossApproves(orderId, first.amount() + second.amount());
        confirmCard(orderId, buyerId, first.amount() + second.amount());
    }

    private void cancel(UUID orderId, UUID buyerId, PaymentLineFixture line, long amount) throws Exception {
        mockMvc.perform(cancelRequest(orderId, buyerId, UUID.randomUUID(), line, amount));
    }

    private MockHttpServletRequestBuilder cancelRequest(
            UUID orderId,
            UUID buyerId,
            UUID requestId,
            PaymentLineFixture line,
            long amount
    ) {
        return post("/internal/payments/cancellations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "orderId": "%s",
                          "buyerMemberId": "%s",
                          "orderCancelRequestId": "%s",
                          "refundType": "PARTIAL",
                          "reason": "단순 변심",
                          "items": [{"orderItemId": "%s", "refundAmount": %d}]
                        }
                        """.formatted(orderId, buyerId, requestId, line.orderItemId(), amount));
    }

    private String refundStatusOf(UUID orderId) {
        return jdbcTemplate.queryForObject(
                "select refund_status from payment.payment_refund where order_id = ?", String.class, orderId);
    }

    private void orderValidatesAs(UUID orderId, UUID buyerId, List<PaymentLineFixture> lines) {
        List<OrderPaymentValidationItemData> items = lines.stream()
                .map(line -> new OrderPaymentValidationItemData(
                        line.orderItemId(), line.sellerId(), line.amount()))
                .toList();
        given(orderPaymentValidationGateway.validate(eq(orderId), eq(buyerId), anyLong()))
                .willReturn(new OrderPaymentValidationData(items));
    }

    private void tossApproves(UUID orderId, long amount) {
        given(tossPaymentGateway.confirm(eq(PAYMENT_KEY), eq(orderId.toString()), anyLong()))
                .willReturn(new TossPaymentConfirmation(
                        PAYMENT_KEY, orderId.toString(), amount, FIXED_AT, "카드", null, "신한", "{}"));
    }

    private void confirmCard(UUID orderId, UUID buyerId, long amount) throws Exception {
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cardConfirmBody(orderId, amount)))
                .andExpect(status().isOk());
    }

    private String cardConfirmBody(UUID orderId, long amount) {
        return """
                {"orderId": "%s", "paymentKey": "%s", "amount": %d}
                """.formatted(orderId, PAYMENT_KEY, amount);
    }
}
