package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goods.payment.application.dto.WithdrawListItemResult;
import com.goods.payment.application.port.WithdrawAccountProtectionPort;
import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.WithdrawRequestNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.repository.WithdrawRequestRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 관리자가 처리 중인 출금 요청을 완료·실패로 마무리하는 흐름을 검증한다.
 */
@ExtendWith(MockitoExtension.class)
class WithdrawServiceTest {

    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final LocalDateTime HANDLED_AT = REQUESTED_AT.plusDays(1);

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private WalletTransactionRepository walletTransactionRepository;

    @Mock
    private WithdrawRequestRepository withdrawRequestRepository;

    @Mock
    private IdentifierGenerator identifierGenerator;

    @Mock
    private TimeProvider timeProvider;

    @Mock
    private WithdrawAccountProtectionPort withdrawAccountProtectionPort;

    @InjectMocks
    private WithdrawService withdrawService;

    private final UUID memberId = UUID.randomUUID();

    private Wallet wallet;

    private WithdrawRequest processingWithdraw(long walletBalance, long withdrawAmount) {
        wallet = WalletFixture.withBalance(UUID.randomUUID(), memberId, walletBalance, REQUESTED_AT);
        WithdrawRequest withdrawRequest = WithdrawRequest.request(UUID.randomUUID(),
                                                                  memberId,
                                                                  wallet.getId(),
                                                                  new Money(withdrawAmount),
                                                                  "encrypted-account",
                                                                  "encrypted-holder",
                                                                  "123***789",
                                                                  REQUESTED_AT);
        WalletTransaction withdrawTransaction = wallet.withdraw(UUID.randomUUID(),
                                                                withdrawRequest.getAmount(),
                                                                withdrawRequest.getWithdrawRequestId(),
                                                                REQUESTED_AT);
        withdrawRequest.awaitTransfer(withdrawTransaction.getId(), REQUESTED_AT);
        return withdrawRequest;
    }

    @Test
    void 송금_완료_처리하면_출금_요청이_완료된다() {
        // given
        WithdrawRequest withdrawRequest = processingWithdraw(20_000L, 10_000L);
        given(withdrawRequestRepository.findByIdForUpdate(withdrawRequest.getWithdrawRequestId()))
                .willReturn(Optional.of(withdrawRequest));
        given(timeProvider.now()).willReturn(HANDLED_AT);

        // when
        WithdrawListItemResult result = withdrawService.completeWithdrawal(withdrawRequest.getWithdrawRequestId());

        // then
        assertThat(result.status()).isEqualTo(WithdrawStatus.COMPLETED);
        assertThat(result.processedAt()).isEqualTo(HANDLED_AT);
        assertThat(wallet.getBalance()).isEqualTo(new Money(10_000L));
    }

    @Test
    void 송금_실패_처리하면_출금액이_지갑으로_되돌아오고_환불_원장이_저장된다() {
        // given
        WithdrawRequest withdrawRequest = processingWithdraw(20_000L, 10_000L);
        given(withdrawRequestRepository.findByIdForUpdate(withdrawRequest.getWithdrawRequestId()))
                .willReturn(Optional.of(withdrawRequest));
        given(walletRepository.findByMemberIdForUpdate(memberId)).willReturn(Optional.of(wallet));
        given(timeProvider.now()).willReturn(HANDLED_AT);
        given(identifierGenerator.generateUuid()).willReturn(UUID.randomUUID());

        // when
        WithdrawListItemResult result = withdrawService.failWithdrawal(withdrawRequest.getWithdrawRequestId(), "예금주 불일치");

        // then
        assertThat(result.status()).isEqualTo(WithdrawStatus.FAILED);
        assertThat(wallet.getBalance()).isEqualTo(new Money(20_000L));
        ArgumentCaptor<WalletTransaction> savedTransaction = ArgumentCaptor.forClass(WalletTransaction.class);
        verify(walletTransactionRepository).save(savedTransaction.capture());
        assertThat(savedTransaction.getValue().getTransactionType()).isEqualTo(WalletTransactionType.WITHDRAWAL_REFUND);
        assertThat(savedTransaction.getValue().getAmount()).isEqualTo(10_000L);
        assertThat(savedTransaction.getValue().getReferenceId()).isEqualTo(withdrawRequest.getWithdrawRequestId());
    }

    @Test
    void 이미_완료된_출금은_실패_처리해도_지갑에_돈이_되돌아오지_않는다() {
        // given
        WithdrawRequest withdrawRequest = processingWithdraw(20_000L, 10_000L);
        withdrawRequest.complete(HANDLED_AT);
        given(withdrawRequestRepository.findByIdForUpdate(withdrawRequest.getWithdrawRequestId()))
                .willReturn(Optional.of(withdrawRequest));
        given(timeProvider.now()).willReturn(HANDLED_AT);

        // when & then
        assertThatThrownBy(() -> withdrawService.failWithdrawal(withdrawRequest.getWithdrawRequestId(), "예금주 불일치"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(wallet.getBalance()).isEqualTo(new Money(10_000L));
        verify(walletTransactionRepository, never()).save(any());
    }

    @Test
    void 없는_출금_요청은_처리할_수_없다() {
        // given
        UUID unknownWithdrawRequestId = UUID.randomUUID();
        given(withdrawRequestRepository.findByIdForUpdate(unknownWithdrawRequestId)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> withdrawService.completeWithdrawal(unknownWithdrawRequestId))
                .isInstanceOf(WithdrawRequestNotFoundException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.WITHDRAW_REQUEST_NOT_FOUND);
    }
}
