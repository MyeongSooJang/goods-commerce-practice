package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.WithdrawAmountBelowMinimumException;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.ProtectedBankAccount;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WithdrawRequestTest {

    private final LocalDateTime requestedAt = LocalDateTime.of(2024, 1, 1, 12, 0, 0);
    private final LocalDateTime processingAt = requestedAt.plusSeconds(1);
    private final LocalDateTime processedAt = requestedAt.plusDays(1);

    private WithdrawRequest requestedWithdraw(long amount) {
        return WithdrawRequest.create(UUID.randomUUID(),
                                      UUID.randomUUID(),
                                      UUID.randomUUID(),
                                      new Money(amount),
                                      new ProtectedBankAccount("encrypted-account", "encrypted-holder", "123***789"),
                                      requestedAt);
    }

    private WithdrawRequest processingWithdraw() {
        WithdrawRequest withdrawRequest = requestedWithdraw(10_000L);
        withdrawRequest.startProcessing(UUID.randomUUID(), processingAt);
        return withdrawRequest;
    }

    @Test
    void 출금을_요청하면_요청_상태이다() {
        WithdrawRequest withdrawRequest = requestedWithdraw(10_000L);

        assertThat(withdrawRequest.getStatus()).isEqualTo(WithdrawStatus.REQUESTED);
    }

    @Test
    void 출금을_요청하면_수수료를_뺀_실수령액이_정해진다() {
        WithdrawRequest withdrawRequest = requestedWithdraw(10_000L);

        assertThat(withdrawRequest.getFee()).isEqualTo(new Money(1_000L));
        assertThat(withdrawRequest.getActualAmount()).isEqualTo(new Money(9_000L));
    }

    @Test
    void 최소_출금액보다_적으면_출금을_요청할_수_없다() {
        assertThatThrownBy(() -> requestedWithdraw(4_999L))
                .isInstanceOf(WithdrawAmountBelowMinimumException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.WITHDRAW_AMOUNT_BELOW_MINIMUM);
    }

    @Test
    void 요청된_출금은_장부를_연결하고_송금_대기_상태가_된다() {
        WithdrawRequest withdrawRequest = requestedWithdraw(10_000L);
        UUID walletTransactionId = UUID.randomUUID();

        withdrawRequest.startProcessing(walletTransactionId, processingAt);

        assertThat(withdrawRequest.getStatus()).isEqualTo(WithdrawStatus.PROCESSING);
        assertThat(withdrawRequest.getWalletTransactionId()).isEqualTo(walletTransactionId);
        assertThat(withdrawRequest.getProcessedAt()).isNull();
    }

    @Test
    void 이미_송금_대기_중인_출금은_다시_송금_대기로_바꿀_수_없다() {
        WithdrawRequest withdrawRequest = processingWithdraw();

        assertThatThrownBy(() -> withdrawRequest.startProcessing(UUID.randomUUID(), processingAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 송금_대기_중인_출금은_완료할_수_있다() {
        WithdrawRequest withdrawRequest = processingWithdraw();

        withdrawRequest.complete(processedAt);

        assertThat(withdrawRequest.getStatus()).isEqualTo(WithdrawStatus.COMPLETED);
        assertThat(withdrawRequest.getProcessedAt()).isEqualTo(processedAt);
    }

    @Test
    void 장부가_연결되지_않은_요청_상태의_출금은_완료할_수_없다() {
        WithdrawRequest withdrawRequest = requestedWithdraw(10_000L);

        assertThatThrownBy(() -> withdrawRequest.complete(processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 이미_완료된_출금은_다시_완료할_수_없다() {
        WithdrawRequest withdrawRequest = processingWithdraw();
        withdrawRequest.complete(processedAt);

        assertThatThrownBy(() -> withdrawRequest.complete(processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 송금_대기_중인_출금은_사유와_함께_실패_처리할_수_있다() {
        WithdrawRequest withdrawRequest = processingWithdraw();

        withdrawRequest.fail("예금주 불일치", processedAt);

        assertThat(withdrawRequest.getStatus()).isEqualTo(WithdrawStatus.FAILED);
        assertThat(withdrawRequest.getFailureReason()).isEqualTo("예금주 불일치");
        assertThat(withdrawRequest.getProcessedAt()).isEqualTo(processedAt);
    }

    @Test
    void 장부가_연결되지_않은_요청_상태의_출금은_실패_처리할_수_없다() {
        WithdrawRequest withdrawRequest = requestedWithdraw(10_000L);

        assertThatThrownBy(() -> withdrawRequest.fail("예금주 불일치", processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 이미_완료된_출금은_실패_처리할_수_없다() {
        WithdrawRequest withdrawRequest = processingWithdraw();
        withdrawRequest.complete(processedAt);

        assertThatThrownBy(() -> withdrawRequest.fail("예금주 불일치", processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 이미_실패한_출금은_완료할_수_없다() {
        WithdrawRequest withdrawRequest = processingWithdraw();
        withdrawRequest.fail("예금주 불일치", processedAt);

        assertThatThrownBy(() -> withdrawRequest.complete(processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 이미_실패한_출금은_다시_실패_처리할_수_없다() {
        WithdrawRequest withdrawRequest = processingWithdraw();
        withdrawRequest.fail("예금주 불일치", processedAt);

        assertThatThrownBy(() -> withdrawRequest.fail("계좌 해지", processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 실패_사유가_비어_있으면_실패_처리할_수_없다() {
        WithdrawRequest withdrawRequest = processingWithdraw();

        assertThatThrownBy(() -> withdrawRequest.fail(" ", processedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("출금 실패 사유는 필수입니다.");
        assertThat(withdrawRequest.getStatus()).isEqualTo(WithdrawStatus.PROCESSING);
    }
}
