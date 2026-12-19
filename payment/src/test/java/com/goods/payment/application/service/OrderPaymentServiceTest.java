package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiLineCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.dto.OrderPaymentCommand;
import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.port.PaymentEventPort;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import com.goods.payment.application.dto.OrderPaymentResult;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentAllocationRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderPaymentService 테스트")
class OrderPaymentServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private WalletTransactionRepository walletTransactionRepository;

    @Mock
    private EscrowRepository escrowRepository;


    @Mock
    private OrderPaymentRepository orderPaymentRepository;

    @Mock
    private OrderPaymentAllocationRepository orderPaymentAllocationRepository;

    @Mock
    private PaymentEventPort paymentEventPort;

    @Mock
    private TransactionTemplate transactionTemplate;

    @Mock
    private IdGenerator idGenerator;

    @Mock
    private TimeProvider timeProvider;

    @InjectMocks
    private OrderPaymentService orderPaymentService;

    private UUID orderId;
    private UUID buyerMemberId;
    private UUID sellerMemberId;
    private UUID buyerWalletId;
    private UUID escrowId;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        buyerMemberId = UUID.randomUUID();
        sellerMemberId = UUID.randomUUID();
        buyerWalletId = UUID.randomUUID();
        escrowId = UUID.randomUUID();
        now = LocalDateTime.of(2024, 1, 1, 12, 0, 0);
        org.mockito.Mockito.lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                ((TransactionCallback<?>) invocation.getArgument(0)).doInTransaction(null));
    }

    private BigDecimal amount(long value) {
        return BigDecimal.valueOf(value);
    }

    @Nested
    @DisplayName("holdPayment() 테스트")
    class HoldPayment {

        @Test
        @DisplayName("정상 결제 시 구매자 금액을 차감하고 seller별 escrow를 생성한다")
        void payOrder_success_decreasesBuyerBalanceAndCreatesEscrow() {
            OrderPaymentCommand command = new OrderPaymentCommand(
                    orderId,
                    buyerMemberId,
                    amount(12_000L),
                    List.of(new OrderPaymentValidationItemData(UUID.randomUUID(), sellerMemberId, amount(12_000L)))
            );
            Wallet buyerWallet = WalletFixture.withBalance(buyerWalletId, buyerMemberId, 20_000L, now);

            given(escrowRepository.existsByOrderId(orderId)).willReturn(false);
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.of(buyerWallet));
            given(timeProvider.now()).willReturn(now);
            given(idGenerator.generateUuid()).willReturn(UUID.randomUUID(), escrowId);
            given(walletRepository.save(any(Wallet.class))).willAnswer(invocation -> invocation.getArgument(0));
            given(walletTransactionRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
            given(escrowRepository.saveAll(any())).willAnswer(invocation -> invocation.getArgument(0));
            given(orderPaymentRepository.save(any(OrderPayment.class))).willAnswer(invocation -> invocation.getArgument(0));
            given(orderPaymentAllocationRepository.saveAll(any())).willAnswer(invocation -> invocation.getArgument(0));

            OrderPaymentResult result = orderPaymentService.holdPayment(command);

            assertThat(result.orderId()).isEqualTo(orderId);
            assertThat(result.buyerWalletId()).isEqualTo(buyerWalletId);
            assertThat(result.escrowIds()).containsExactly(escrowId);
            assertThat(result.paidAmount()).isEqualTo(amount(12_000L));
            assertThat(result.buyerWalletBalance()).isEqualTo(amount(8_000L));
            verify(walletRepository).save(any(Wallet.class));
            verify(walletTransactionRepository).save(any());
            verify(escrowRepository).saveAll(any());
        }

        @Test
        @DisplayName("seller가 여러 명이면 buyer는 한 번만 차감하고 escrow는 여러 건을 생성한다")
        void payOrder_multiSeller_createsMultipleEscrows() {
            UUID secondSellerId = UUID.randomUUID();
            UUID secondEscrowId = UUID.randomUUID();
            OrderPaymentCommand command = new OrderPaymentCommand(
                    orderId,
                    buyerMemberId,
                    amount(12_000L),
                    List.of(
                            new OrderPaymentValidationItemData(UUID.randomUUID(), sellerMemberId, amount(7_000L)),
                            new OrderPaymentValidationItemData(UUID.randomUUID(), secondSellerId, amount(5_000L))
                    )
            );
            Wallet buyerWallet = WalletFixture.withBalance(buyerWalletId, buyerMemberId, 20_000L, now);

            given(escrowRepository.existsByOrderId(orderId)).willReturn(false);
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.of(buyerWallet));
            given(timeProvider.now()).willReturn(now);
            given(idGenerator.generateUuid())
                    .willReturn(UUID.randomUUID(), escrowId, secondEscrowId);
            given(walletRepository.save(any(Wallet.class))).willAnswer(invocation -> invocation.getArgument(0));
            given(walletTransactionRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
            given(escrowRepository.saveAll(any())).willAnswer(invocation -> invocation.getArgument(0));
            given(orderPaymentRepository.save(any(OrderPayment.class))).willAnswer(invocation -> invocation.getArgument(0));
            given(orderPaymentAllocationRepository.saveAll(any())).willAnswer(invocation -> invocation.getArgument(0));

            OrderPaymentResult result = orderPaymentService.holdPayment(command);

            assertThat(result.escrowIds()).containsExactly(escrowId, secondEscrowId);
            assertThat(result.buyerWalletBalance()).isEqualTo(amount(8_000L));
            verify(walletTransactionRepository).save(any());
            verify(escrowRepository).saveAll(any());
        }

        @Test
        @DisplayName("이미 같은 orderId의 escrow가 있으면 기존 결과를 재사용한다")
        void payOrder_duplicateOrder_returnsExistingResult() {
            OrderPaymentCommand command = new OrderPaymentCommand(
                    orderId,
                    buyerMemberId,
                    amount(12_000L),
                    List.of(new OrderPaymentValidationItemData(UUID.randomUUID(), sellerMemberId, amount(12_000L)))
            );
            Escrow existingEscrow = Escrow.hold(
                    escrowId,
                    orderId,
                    UUID.randomUUID(),
                    sellerMemberId,
                    new Money(12_000L),
                    now
            );
            Wallet buyerWallet = WalletFixture.withBalance(buyerWalletId, buyerMemberId, 20_000L, now);

            given(escrowRepository.existsByOrderId(orderId)).willReturn(true);
            given(escrowRepository.findAllByOrderId(orderId)).willReturn(List.of(existingEscrow));
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.of(buyerWallet));

            OrderPaymentResult result = orderPaymentService.holdPayment(command);

            assertThat(result.escrowIds()).containsExactly(escrowId);
            assertThat(result.buyerWalletBalance()).isEqualTo(amount(20_000L));
            verify(walletRepository, never()).save(any());
            verify(walletTransactionRepository, never()).save(any());
            verify(escrowRepository, never()).saveAll(any());
        }

        @Test
        @DisplayName("구매자 지갑이 없으면 WalletNotFoundException을 발생시킨다")
        void payOrder_walletNotFound_throwsException() {
            OrderPaymentCommand command = new OrderPaymentCommand(
                    orderId,
                    buyerMemberId,
                    amount(12_000L),
                    List.of(new OrderPaymentValidationItemData(UUID.randomUUID(), sellerMemberId, amount(12_000L)))
            );

            given(escrowRepository.existsByOrderId(orderId)).willReturn(false);
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.empty());

            assertThatThrownBy(() -> orderPaymentService.holdPayment(command))
                    .isInstanceOf(WalletNotFoundException.class);
        }

        @Test
        @DisplayName("금액이 부족하면 구매자 차감 없이 실패한다")
        void payOrder_insufficientBalance_throwsException() {
            OrderPaymentCommand command = new OrderPaymentCommand(
                    orderId,
                    buyerMemberId,
                    amount(12_000L),
                    List.of(new OrderPaymentValidationItemData(UUID.randomUUID(), sellerMemberId, amount(12_000L)))
            );
            Wallet buyerWallet = WalletFixture.withBalance(buyerWalletId, buyerMemberId, 5_000L, now);

            given(escrowRepository.existsByOrderId(orderId)).willReturn(false);
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.of(buyerWallet));
            given(timeProvider.now()).willReturn(now);

            assertThatThrownBy(() -> orderPaymentService.holdPayment(command))
                    .isInstanceOf(InsufficientWalletBalanceException.class);

            verify(walletRepository, never()).save(any());
            verify(walletTransactionRepository, never()).save(any());
            verify(escrowRepository, never()).saveAll(any());
        }
    }

    @Nested
    @DisplayName("payOrder() 테스트")
    class PayOrder {

        private OrderPaymentApiCommand request(long price) {
            BigDecimal total = amount(price);
            return new OrderPaymentApiCommand(
                    orderId,
                    buyerMemberId,
                    total,
                    Instant.parse("2026-12-01T00:00:00Z"),
                    List.of(new OrderPaymentApiLineCommand(UUID.randomUUID(), sellerMemberId, total, 1, total)));
        }

        @Test
        @DisplayName("지갑 잔액이 부족하면 잔액 부족 실패로 응답하고 실패 이벤트를 발행한다")
        void payOrder_insufficientBalance_returnsFailed() {
            Wallet buyerWallet = WalletFixture.withBalance(buyerWalletId, buyerMemberId, 5_000L, now);
            given(escrowRepository.existsByOrderId(orderId)).willReturn(false);
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.of(buyerWallet));
            given(timeProvider.now()).willReturn(now);

            OrderPaymentApiResult result = orderPaymentService.payOrder(request(12_000L));

            assertThat(result.status()).isEqualTo("FAILED");
            assertThat(result.reasonCode()).isEqualTo(OrderPaymentFailureCode.INSUFFICIENT_BALANCE.name());
            verify(paymentEventPort).announceOrderPaymentFailed(
                    orderId, buyerMemberId, amount(12_000L), OrderPaymentFailureCode.INSUFFICIENT_BALANCE);
        }

        @Test
        @DisplayName("결제 중 예상하지 못한 예외가 나면 내부 오류 실패로 응답한다")
        void payOrder_unexpectedError_returnsInternalError() {
            Wallet buyerWallet = WalletFixture.withBalance(buyerWalletId, buyerMemberId, 20_000L, now);
            given(escrowRepository.existsByOrderId(orderId)).willReturn(false);
            given(walletRepository.findByMemberId(buyerMemberId)).willReturn(java.util.Optional.of(buyerWallet));
            given(timeProvider.now()).willReturn(now);
            given(idGenerator.generateUuid()).willReturn(UUID.randomUUID());
            given(escrowRepository.saveAll(any())).willThrow(new IllegalStateException("저장 실패"));

            OrderPaymentApiResult result = orderPaymentService.payOrder(request(12_000L));

            assertThat(result.reasonCode()).isEqualTo(OrderPaymentFailureCode.INTERNAL_ERROR.name());
        }
    }
}
