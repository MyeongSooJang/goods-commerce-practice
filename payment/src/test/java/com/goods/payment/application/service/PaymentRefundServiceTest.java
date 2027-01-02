package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.payment.application.dto.PaymentRefundCommand;
import com.goods.payment.application.dto.PaymentRefundItemCommand;
import com.goods.payment.application.dto.PaymentRefundResult;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.repository.CardTransactionRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.PaymentRefundAllocationRepository;
import com.goods.payment.domain.repository.PaymentRefundItemRepository;
import com.goods.payment.domain.repository.PaymentRefundRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.service.TossPaymentGateway;
import com.goods.payment.application.port.PaymentEventPort;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentRefundService 테스트")
class PaymentRefundServiceTest {

    @Mock
    private PaymentRefundRepository paymentRefundRepository;

    @Mock
    private PaymentRefundAllocationRepository paymentRefundAllocationRepository;

    @Mock
    private PaymentRefundItemRepository paymentRefundItemRepository;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private WalletTransactionRepository walletTransactionRepository;

    @Mock
    private CardTransactionRepository cardTransactionRepository;

    @Mock
    private EscrowRepository escrowRepository;

    @Mock
    private TossPaymentGateway tossPaymentGateway;

    @Mock
    private IdGenerator idGenerator;

    @Mock
    private TimeProvider timeProvider;

    @Mock
    private OrderPaymentRepository orderPaymentRepository;

    @Mock
    private PaymentEventPort paymentEventPort;

    @Spy
    private TransactionTemplate transactionTemplate = new TransactionTemplate(mock(PlatformTransactionManager.class));

    @Mock
    private AuctionDepositRepository auctionDepositRepository;

    @Mock
    private AuctionDepositForfeitService auctionDepositForfeitService;

    @Mock
    private AuctionDepositRefundService auctionDepositRefundService;

    @InjectMocks
    private PaymentRefundService paymentRefundService;

    private UUID orderId;
    private UUID buyerMemberId;
    private UUID orderItemId;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        buyerMemberId = UUID.randomUUID();
        orderItemId = UUID.randomUUID();
        now = LocalDateTime.of(2026, 1, 1, 12, 0);

        given(timeProvider.now()).willReturn(now);
        given(idGenerator.generateUuid()).willAnswer(invocation -> UUID.randomUUID());
        given(paymentRefundRepository.findByOrderCancelRequestId(any())).willReturn(Optional.empty());
        given(paymentRefundRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
        given(paymentRefundItemRepository.saveAll(any())).willAnswer(invocation -> invocation.getArgument(0));
        given(orderPaymentRepository.findByOrderId(orderId)).willReturn(Optional.of(orderPayment()));
    }

    @Test
    @DisplayName("다른 구매자가 취소를 요청하면 돈이 움직이기 전에 실패한다")
    void 다른_구매자가_취소를_요청하면_돈이_움직이기_전에_실패한다() {
        // given
        // when
        PaymentRefundResult result = paymentRefundService.requestCancellation(command(UUID.randomUUID(), 22_000));

        // then
        assertThat(result.refundStatus()).isEqualTo(PaymentRefundStatus.FAILED);
        verifyNoInteractions(walletRepository, walletTransactionRepository, tossPaymentGateway);
        verifyEscrowNotSaved();
    }

    @Test
    @DisplayName("이미 환불된 에스크로를 다시 취소하면 돈이 움직이기 전에 실패한다")
    void 이미_환불된_에스크로를_다시_취소하면_돈이_움직이기_전에_실패한다() {
        // given
        Escrow refundedEscrow = heldEscrow(22_000);
        refundedEscrow.refund(new Money(22_000), now);
        given(escrowRepository.findAllByOrderItemIdIn(List.of(orderItemId))).willReturn(List.of(refundedEscrow));

        // when
        PaymentRefundResult result = paymentRefundService.requestCancellation(command(buyerMemberId, 22_000));

        // then
        assertThat(result.refundStatus()).isEqualTo(PaymentRefundStatus.FAILED);
        verifyNoInteractions(walletRepository, walletTransactionRepository, tossPaymentGateway);
        verifyEscrowNotSaved();
    }

    @Test
    @DisplayName("환불 금액이 에스크로 잔액과 다르면 돈이 움직이기 전에 실패한다")
    void 환불_금액이_에스크로_잔액과_다르면_돈이_움직이기_전에_실패한다() {
        // given
        Escrow heldEscrow = heldEscrow(22_000);
        given(escrowRepository.findAllByOrderItemIdIn(List.of(orderItemId))).willReturn(List.of(heldEscrow));

        // when
        PaymentRefundResult result = paymentRefundService.requestCancellation(command(buyerMemberId, 10_000));

        // then
        assertThat(result.refundStatus()).isEqualTo(PaymentRefundStatus.FAILED);
        assertThat(heldEscrow.getAmount()).isEqualTo(new Money(22_000));
        assertThat(heldEscrow.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        verifyNoInteractions(walletRepository, walletTransactionRepository, tossPaymentGateway);
        verifyEscrowNotSaved();
    }

    private void verifyEscrowNotSaved() {
        verify(escrowRepository, never()).saveAll(any());
    }

    private Escrow heldEscrow(long amount) {
        return Escrow.hold(
                UUID.randomUUID(),
                orderId,
                orderItemId,
                UUID.randomUUID(),
                new Money(amount),
                now
        );
    }

    private OrderPayment orderPayment() {
        return OrderPayment.createSucceeded(
                UUID.randomUUID(),
                orderId,
                buyerMemberId,
                new Money(50_000),
                OrderPaymentMethod.WALLET,
                now
        );
    }

    private PaymentRefundCommand command(UUID requestedBuyerMemberId, long refundAmount) {
        return new PaymentRefundCommand(
                orderId,
                requestedBuyerMemberId,
                UUID.randomUUID(),
                PaymentRefundType.PARTIAL,
                "단순 변심",
                List.of(new PaymentRefundItemCommand(orderItemId, refundAmount)),
                null,
                null
        );
    }
}
