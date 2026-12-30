package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.goods.payment.domain.service.TossPaymentConfirmation;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.http.MediaType;

class WalletConcurrencyTest extends PaymentCharacterizationTest {

    private static final int CONCURRENT_REQUESTS = 4;
    private static final int REPEAT = 5;

    @RepeatedTest(REPEAT)
    void 같은_구매자의_주문_여러_건을_동시에_결제하면_모두_차감된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        List<Callable<String>> payments = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            payments.add(() -> payStatus(UUID.randomUUID(), buyerId, line(10_000)));
        }

        // when
        List<String> statuses = runConcurrently(payments);

        // then
        assertThat(statuses).containsOnly("SUCCESS");
        assertThat(balanceOf(buyerId)).isEqualTo(10_000);
    }

    @RepeatedTest(REPEAT)
    void 한_건만_결제할_잔액이면_동시에_결제해도_한_건만_성공한다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(10_000);

        // when
        List<String> statuses = runConcurrently(List.of(
                () -> payStatus(UUID.randomUUID(), buyerId, line(10_000)),
                () -> payStatus(UUID.randomUUID(), buyerId, line(10_000))
        ));

        // then
        assertThat(statuses).containsExactlyInAnyOrder("SUCCESS", "FAILED");
        assertThat(balanceOf(buyerId)).isZero();
    }

    @RepeatedTest(REPEAT)
    void 같은_주문의_결제가_동시에_와도_모두_성공으로_답하고_한_번만_차감한다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture item = line(10_000);

        // when
        List<String> statuses = runConcurrently(List.of(
                () -> payStatus(orderId, buyerId, item),
                () -> payStatus(orderId, buyerId, item)
        ));

        // then
        assertThat(statuses).containsOnly("SUCCESS");
        assertThat(balanceOf(buyerId)).isEqualTo(40_000);
    }

    @RepeatedTest(REPEAT)
    void 같은_구매자의_주문_여러_건을_동시에_환불하면_모두_입금된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(40_000);
        List<Callable<String>> refunds = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            UUID orderId = UUID.randomUUID();
            PaymentLineFixture item = line(10_000);
            payWithWallet(orderId, buyerId, List.of(item));
            refunds.add(() -> refundStatus(orderId, buyerId, item));
        }

        // when
        List<String> statuses = runConcurrently(refunds);

        // then
        assertThat(statuses).containsOnly("SUCCEEDED");
        assertThat(balanceOf(buyerId)).isEqualTo(40_000);
    }

    @RepeatedTest(REPEAT)
    void 환불과_결제가_동시에_일어나도_잔액이_덮어써지지_않는다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        UUID refundOrderId = UUID.randomUUID();
        PaymentLineFixture refundItem = line(20_000);
        payWithWallet(refundOrderId, buyerId, List.of(refundItem));

        // when
        List<String> statuses = runConcurrently(List.of(
                () -> refundStatus(refundOrderId, buyerId, refundItem),
                () -> payStatus(UUID.randomUUID(), buyerId, line(10_000))
        ));

        // then
        assertThat(statuses).containsExactly("SUCCEEDED", "SUCCESS");
        assertThat(balanceOf(buyerId)).isEqualTo(40_000);
    }

    @RepeatedTest(REPEAT)
    void 같은_회원의_충전_두_건이_동시에_승인되면_모두_입금된다() throws Exception {
        // given
        UUID memberId = memberWithBalance(0);
        tossApprovesAfterBothArrive();
        String first = createCharge(memberId, 10_000);
        String second = createCharge(memberId, 10_000);

        // when
        List<String> statuses = runConcurrently(List.of(
                () -> confirmStatus(first, memberId, 10_000),
                () -> confirmStatus(second, memberId, 10_000)
        ));

        // then
        assertThat(statuses).containsOnly("CONFIRM_SUCCESS");
        assertThat(balanceOf(memberId)).isEqualTo(20_000);
    }

    @RepeatedTest(REPEAT)
    void 같은_충전의_승인이_동시에_두_번_와도_한_번만_입금한다() throws Exception {
        // given
        UUID memberId = memberWithBalance(0);
        tossApprovesAfterBothArrive();
        String charge = createCharge(memberId, 10_000);

        // when
        List<String> statuses = runConcurrently(List.of(
                () -> confirmStatus(charge, memberId, 10_000),
                () -> confirmStatus(charge, memberId, 10_000)
        ));

        // then
        assertThat(statuses).containsExactlyInAnyOrder("CONFIRM_SUCCESS", "INVALID_STATE");
        assertThat(balanceOf(memberId)).isEqualTo(10_000);
        assertThat(chargeLedgerCount(charge)).isEqualTo(1);
    }

    private List<String> runConcurrently(List<Callable<String>> requests) throws Exception {
        CyclicBarrier start = new CyclicBarrier(requests.size());
        try (ExecutorService executor = Executors.newFixedThreadPool(requests.size())) {
            List<Future<String>> futures = requests.stream()
                    .map(request -> executor.submit(() -> {
                        start.await();
                        return request.call();
                    }))
                    .toList();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }

    private void tossApprovesAfterBothArrive() {
        CyclicBarrier bothConfirming = new CyclicBarrier(2);
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong())).willAnswer(invocation -> {
            bothConfirming.await();
            return new TossPaymentConfirmation(
                    invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                    FIXED_AT, "카드", null, null, "{}");
        });
    }

    private String payStatus(UUID orderId, UUID buyerId, PaymentLineFixture item) throws Exception {
        String response = send("/internal/payments/orders", buyerId, """
                {
                  "orderId": "%s", "buyerId": "%s", "totalPrice": %d, "requestedAt": "2026-01-01T03:00:00Z",
                  "orderLines": [{"orderItemId": "%s", "sellerId": "%s", "unitPriceSnapshot": %d, "quantity": 1, "lineTotalPrice": %d}]
                }
                """.formatted(orderId, buyerId, item.amount(), item.orderItemId(), item.sellerId(), item.amount(), item.amount()));
        return JsonPath.read(response, "$.data.status");
    }

    private String refundStatus(UUID orderId, UUID buyerId, PaymentLineFixture item) throws Exception {
        String response = send("/internal/payments/cancellations", buyerId, """
                {
                  "orderId": "%s", "buyerMemberId": "%s", "orderCancelRequestId": "%s", "refundType": "FULL",
                  "reason": "단순 변심", "items": [{"orderItemId": "%s", "refundAmount": %d}]
                }
                """.formatted(orderId, buyerId, UUID.randomUUID(), item.orderItemId(), item.amount()));
        return JsonPath.read(response, "$.data.refundStatus");
    }

    private String createCharge(UUID memberId, long amount) throws Exception {
        String response = send("/api/payments/charge", memberId, "{\"amount\": %d}".formatted(amount));
        return JsonPath.read(response, "$.data.chargeId");
    }

    private String confirmStatus(String chargeId, UUID memberId, long amount) throws Exception {
        String pgOrderId = jdbcTemplate.queryForObject(
                "SELECT pg_order_id FROM payment.charge WHERE charge_id = ?::uuid", String.class, chargeId);
        String response = send("/api/payments/confirm", memberId, """
                {"chargeId": "%s", "paymentKey": "key-%s", "orderId": "%s", "amount": %d}
                """.formatted(chargeId, chargeId, pgOrderId, amount));
        List<String> statuses = JsonPath.read(response, "$..chargeStatus");
        List<String> errorCodes = JsonPath.read(response, "$..code");
        return statuses.isEmpty() ? errorCodes.getFirst() : statuses.getFirst();
    }

    private int chargeLedgerCount(String chargeId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment.wallet_transaction WHERE reference_id = ?::uuid", Integer.class, chargeId);
    }

    private String send(String path, UUID memberId, String body) throws Exception {
        return mockMvc.perform(asMember(post(path), memberId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getContentAsString();
    }
}
