package com.goods.payment.characterization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.OrderPaymentValidationGateway;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 리팩터링 전 payment의 돈 흐름을 진입점(HTTP, Kafka consumer)에서 고정하는 특성 테스트의 기반이다.
 * 로컬 Postgres를 쓰고, 바깥 시스템(Toss, order Feign, 카드 결과 발행)만 가짜로 바꾼다.
 * 검증은 리팩터링 뒤에도 같아야 하는 결과(지갑 잔액, 에스크로 금액·상태, 응답, 발행 이벤트)로만 한다.
 * 이미 알려진 버그 동작(PAYMENT-BEHAVIOR-MAP.md P1~P20, N1~N4)은 고정하지 않는다.
 */
@SpringBootTest
abstract class PaymentCharacterizationTest {

    protected static final LocalDateTime FIXED_AT = LocalDateTime.of(2026, 1, 1, 12, 0);

    protected MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    protected WalletRepository walletRepository;

    @Autowired
    protected EscrowRepository escrowRepository;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @MockitoBean
    protected TossPaymentGateway tossPaymentGateway;

    @MockitoBean
    protected OrderPaymentValidationGateway orderPaymentValidationGateway;

    @MockitoBean
    protected CardConfirmResultEventPublisher cardConfirmResultEventPublisher;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    protected UUID memberWithBalance(long balance) {
        UUID memberId = UUID.randomUUID();
        Wallet wallet = WalletFixture.withBalance(UUID.randomUUID(), memberId, balance, FIXED_AT);
        walletRepository.save(wallet);
        return memberId;
    }

    protected long balanceOf(UUID memberId) {
        return walletRepository.findByMemberId(memberId).orElseThrow().getBalance().amount();
    }

    protected MockHttpServletRequestBuilder asMember(MockHttpServletRequestBuilder request, UUID memberId, String role) {
        return request
                .header("X-Member-Id", memberId.toString())
                .header("X-Member-Role", role)
                .header("X-Session-Id", UUID.randomUUID().toString());
    }

    /**
     * 지갑 결제를 한다. 항목마다 판매자와 금액을 받는다.
     */
    protected void payWithWallet(UUID orderId, UUID buyerId, List<PaymentLineFixture> lines) throws Exception {
        long total = lines.stream().mapToLong(PaymentLineFixture::amount).sum();
        String orderLines = String.join(",", lines.stream()
                .map(line -> """
                        {"orderItemId": "%s", "sellerId": "%s", "unitPriceSnapshot": %d, "quantity": 1, "lineTotalPrice": %d}
                        """.formatted(line.orderItemId(), line.sellerId(), line.amount(), line.amount()))
                .toList());
        mockMvc.perform(post("/internal/payments/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s",
                                  "buyerId": "%s",
                                  "totalPrice": %d,
                                  "requestedAt": "2026-01-01T03:00:00Z",
                                  "orderLines": [%s]
                                }
                                """.formatted(orderId, buyerId, total, orderLines)))
                .andExpect(status().isOk());
    }

    protected Escrow escrowOf(UUID orderId, UUID orderItemId) {
        return escrowsOf(orderId).stream()
                .filter(escrow -> escrow.getOrderItemId().equals(orderItemId))
                .findFirst()
                .orElseThrow();
    }

    protected List<Escrow> escrowsOf(UUID orderId) {
        return escrowRepository.findAllByOrderId(orderId);
    }

    protected long escrowAmount(UUID orderId, UUID orderItemId) {
        return escrowOf(orderId, orderItemId).getAmount().amount();
    }

    protected String refundResultStatus(UUID orderId) {
        return jdbcTemplate.queryForObject("""
                SELECT payload::json -> 'payload' ->> 'status' FROM payment.outbox_events
                WHERE event_type = 'ORDER_REFUND_RESULT' AND aggregate_id = ?
                """, String.class, orderId.toString());
    }

    protected int outboxCount(String eventType, String aggregateId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment.outbox_events WHERE event_type = ? AND aggregate_id = ?",
                Integer.class, eventType, aggregateId);
        return count == null ? 0 : count;
    }
}
