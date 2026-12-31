package com.goods.payment.characterization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.application.service.ConfirmChargeService;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.repository.ChargeRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class ChargeRecoveryCharacterizationTest extends PaymentCharacterizationTest {

    @Autowired
    private ConfirmChargeService confirmChargeService;

    @Autowired
    private ChargeRepository chargeRepository;

    private UUID memberId;
    private UUID chargeId;
    private String pgOrderId;
    private String paymentKey;

    @BeforeEach
    void createCharge() throws Exception {
        memberId = memberWithBalance(0);
        paymentKey = "payKey-" + UUID.randomUUID();
        String response = mockMvc.perform(asMember(post("/api/payments/charge"), memberId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 10000}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        chargeId = UUID.fromString(JsonPath.read(response, "$.data.chargeId"));
        pgOrderId = JsonPath.read(response, "$.data.pgOrderId");
    }

    @Test
    void 승인_응답이_없었지만_Toss에서_승인된_충전은_복구하면_잔액에_반영된다() throws Exception {
        // given
        confirmWithoutResponse();
        doReturn(tossPayment("DONE")).when(tossPaymentGateway).findPayment(paymentKey);

        // when
        confirmChargeService.recoverPendingCharge(chargeId);

        // then
        assertThat(balanceOf(memberId)).isEqualTo(10_000);
        assertThat(chargeStatus()).isEqualTo("CONFIRM_SUCCESS");
    }

    @Test
    void 이미_복구한_충전을_다시_복구해도_잔액은_한_번만_늘어난다() throws Exception {
        confirmWithoutResponse();
        doReturn(tossPayment("DONE")).when(tossPaymentGateway).findPayment(paymentKey);
        confirmChargeService.recoverPendingCharge(chargeId);

        confirmChargeService.recoverPendingCharge(chargeId);

        assertThat(balanceOf(memberId)).isEqualTo(10_000);
    }

    @Test
    void Toss에서_승인되지_않은_충전은_복구하면_실패가_된다() throws Exception {
        confirmWithoutResponse();
        doReturn(tossPayment("EXPIRED")).when(tossPaymentGateway).findPayment(paymentKey);

        confirmChargeService.recoverPendingCharge(chargeId);

        assertThat(chargeStatus()).isEqualTo("CONFIRM_FAILED");
        assertThat(balanceOf(memberId)).isZero();
    }

    @Test
    void Toss_상태가_확정되지_않은_충전은_대기로_남는다() throws Exception {
        confirmWithoutResponse();
        doReturn(tossPayment("IN_PROGRESS")).when(tossPaymentGateway).findPayment(paymentKey);

        confirmChargeService.recoverPendingCharge(chargeId);

        assertThat(chargeStatus()).isEqualTo("PENDING");
        assertThat(balanceOf(memberId)).isZero();
    }

    @Test
    void 승인_결과를_기다리는_충전에_결제창_실패가_와도_대기로_남는다() throws Exception {
        confirmWithoutResponse();

        mockMvc.perform(post("/api/payments/charge/fail")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": "%s", "code": "USER_CANCEL", "message": "취소"}
                                """.formatted(pgOrderId)))
                .andExpect(status().is4xxClientError());

        assertThat(chargeStatus()).isEqualTo("PENDING");
    }

    @Test
    void 승인을_요청한_오래된_대기_충전만_복구_대상이_된다() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        assertThat(chargeRepository.findIdsAwaitingConfirmationResultRequestedBefore(now.plusDays(1)))
                .doesNotContain(chargeId);

        confirmWithoutResponse();

        assertThat(chargeRepository.findIdsAwaitingConfirmationResultRequestedBefore(now.plusDays(1)))
                .contains(chargeId);
        assertThat(chargeRepository.findIdsAwaitingConfirmationResultRequestedBefore(now.minusDays(1)))
                .doesNotContain(chargeId);
    }

    private void confirmWithoutResponse() throws Exception {
        doThrow(new PaymentGatewayException("read timed out"))
                .when(tossPaymentGateway).confirm(any(), any(), anyLong());
        mockMvc.perform(asMember(post("/api/payments/confirm"), memberId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"chargeId": "%s", "paymentKey": "%s", "orderId": "%s", "amount": 10000}
                                """.formatted(chargeId, paymentKey, pgOrderId)))
                .andExpect(status().is5xxServerError());
    }

    private TossPayment tossPayment(String tossStatus) {
        return new TossPayment(paymentKey, tossStatus, pgOrderId, 10_000, FIXED_AT, "계좌이체", "92", List.of(), "{}");
    }

    private String chargeStatus() {
        return jdbcTemplate.queryForObject("SELECT charge_status FROM payment.charge WHERE charge_id = ?",
                                           String.class,
                                           chargeId);
    }
}
