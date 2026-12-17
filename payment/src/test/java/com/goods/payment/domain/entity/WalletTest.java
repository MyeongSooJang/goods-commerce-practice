package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.domain.enumtype.BankCode;
import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.ProtectedBankAccount;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Wallet 도메인 테스트")
class WalletTest {

    private final UUID walletId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private final UUID referenceId = UUID.randomUUID();
    private final LocalDateTime now = LocalDateTime.of(2024, 1, 1, 12, 0, 0);
    private final LocalDateTime later = now.plusMinutes(5);

    private Wallet walletWithBalance(long balance) {
        return WalletFixture.withBalance(walletId, memberId, balance, now);
    }

    private Money won(long amount) {
        return new Money(amount);
    }

    private WithdrawRequest withdrawRequest(UUID requesterId, long amount) {
        return WithdrawRequest.create(referenceId,
                                      requesterId,
                                      won(amount),
                                      new ProtectedBankAccount(BankCode.KB, "encrypted-account", "encrypted-holder", "123-****-6789"),
                                      now);
    }

    @Nested
    @DisplayName("지갑 개설")
    class Create {

        @Test
        void 새로_개설한_지갑의_잔액은_0원이다() {
            Wallet wallet = Wallet.create(walletId, memberId, now);

            assertThat(wallet.getBalance()).isEqualTo(Money.ZERO);
        }
    }

    @Nested
    @DisplayName("잔액을 늘리는 행동")
    class Deposit {

        @Test
        void 충전하면_잔액이_늘고_충전_원장이_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.charge(UUID.randomUUID(), won(5_000), referenceId, later);

            assertThat(wallet.getBalance()).isEqualTo(won(15_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.CHARGE);
            assertThat(transaction.getAmount()).isEqualTo(5000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(15000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.CHARGE);
            assertThat(transaction.getDescription()).isEqualTo("지갑 충전");
            assertThat(transaction.getReferenceId()).isEqualTo(referenceId);
        }

        @Test
        void 결제_환불을_받으면_잔액이_늘고_환불_원장이_양수로_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.receiveRefund(UUID.randomUUID(), won(3_000), referenceId, later);

            assertThat(wallet.getBalance()).isEqualTo(won(13_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.REFUND);
            assertThat(transaction.getAmount()).isEqualTo(3000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(13000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.REFUND);
            assertThat(transaction.getDescription()).isEqualTo("주문 환불");
        }

        @Test
        void 경매_보증금을_돌려받으면_잔액이_늘고_보증금_환불_원장이_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.returnAuctionDeposit(UUID.randomUUID(), won(1_000), referenceId, later);

            assertThat(wallet.getBalance()).isEqualTo(won(11_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.AUCTION_DEPOSIT_REFUND);
            assertThat(transaction.getAmount()).isEqualTo(1000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(11000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.AUCTION_BID);
            assertThat(transaction.getDescription()).isEqualTo("경매 보증금 환불");
        }

        @Test
        void 정산금을_받으면_잔액이_늘고_받은_정산_유형으로_원장이_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.receiveSettlement(
                    UUID.randomUUID(), won(7_000), referenceId, WalletTransactionReferenceType.MONTHLY_SETTLEMENT, later);

            assertThat(wallet.getBalance()).isEqualTo(won(17_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.SETTLEMENT);
            assertThat(transaction.getAmount()).isEqualTo(7000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(17000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.MONTHLY_SETTLEMENT);
            assertThat(transaction.getDescription()).isEqualTo("정산 지급");
        }

        @Test
        void 송금에_실패한_출금액을_되돌리면_잔액이_늘고_출금_환불_원장이_양수로_남는다() {
            Wallet wallet = walletWithBalance(10_000);
            WithdrawRequest withdrawRequest = withdrawRequest(memberId, 6_000);
            withdrawRequest.fail("예금주 불일치", later);

            WalletTransaction transaction = wallet.refundWithdrawal(UUID.randomUUID(), withdrawRequest, later);

            assertThat(wallet.getBalance()).isEqualTo(won(16_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.WITHDRAWAL_REFUND);
            assertThat(transaction.getAmount()).isEqualTo(6000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(16000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.WITHDRAW_REQUEST);
            assertThat(transaction.getReferenceId()).isEqualTo(referenceId);
            assertThat(transaction.getDescription()).isEqualTo("출금 실패 환불");
        }

        @Test
        void 잔액이_바뀌면_변경_시각이_갱신된다() {
            Wallet wallet = walletWithBalance(10_000);

            wallet.charge(UUID.randomUUID(), won(1_000), referenceId, later);

            assertThat(wallet.getUpdatedAt()).isEqualTo(later);
        }

        @Test
        void 넣는_금액이_0원이면_넣을_수_없다() {
            Wallet wallet = walletWithBalance(10_000);

            assertThatThrownBy(() -> wallet.charge(UUID.randomUUID(), Money.ZERO, referenceId, later))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("잔액을 줄이는 행동")
    class Withdraw {

        @Test
        void 주문을_결제하면_잔액이_줄고_구매_원장이_음수로_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.payOrder(UUID.randomUUID(), won(4_000), referenceId, later);

            assertThat(wallet.getBalance()).isEqualTo(won(6_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.PURCHASE);
            assertThat(transaction.getAmount()).isEqualTo(-4000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(6000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.ORDER);
            assertThat(transaction.getDescription()).isEqualTo("주문 결제");
        }

        @Test
        void 경매_보증금을_묶으면_잔액이_줄고_보증금_보관_원장이_음수로_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.holdAuctionDeposit(UUID.randomUUID(), won(1_000), referenceId, later);

            assertThat(wallet.getBalance()).isEqualTo(won(9_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.AUCTION_DEPOSIT_HOLD);
            assertThat(transaction.getAmount()).isEqualTo(-1000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(9000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.AUCTION_BID);
            assertThat(transaction.getDescription()).isEqualTo("경매 보증금 예치");
        }

        @Test
        void 출금하면_잔액이_줄고_출금_원장이_음수로_남는다() {
            Wallet wallet = walletWithBalance(10_000);

            WalletTransaction transaction = wallet.withdraw(UUID.randomUUID(), withdrawRequest(memberId, 6_000), later);

            assertThat(wallet.getBalance()).isEqualTo(won(4_000));
            assertThat(transaction.getTransactionType()).isEqualTo(WalletTransactionType.WITHDRAWAL);
            assertThat(transaction.getAmount()).isEqualTo(-6000L);
            assertThat(transaction.getBalanceAfter()).isEqualTo(new Money(4000L));
            assertThat(transaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.WITHDRAW_REQUEST);
            assertThat(transaction.getDescription()).isEqualTo("출금");
        }

        @Test
        void 잔액과_같은_금액을_빼면_잔액이_0원이_된다() {
            Wallet wallet = walletWithBalance(3_000);

            wallet.payOrder(UUID.randomUUID(), won(3_000), referenceId, later);

            assertThat(wallet.getBalance()).isEqualTo(Money.ZERO);
        }

        @Test
        void 잔액보다_큰_금액은_뺄_수_없다() {
            Wallet wallet = walletWithBalance(3_000);

            assertThatThrownBy(() -> wallet.payOrder(UUID.randomUUID(), won(3_001), referenceId, later))
                    .isInstanceOf(InsufficientWalletBalanceException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INSUFFICIENT_WALLET_BALANCE);
        }

        @Test
        void 잔액이_부족해_실패하면_잔액은_그대로다() {
            Wallet wallet = walletWithBalance(3_000);

            assertThatThrownBy(() -> wallet.withdraw(UUID.randomUUID(), withdrawRequest(memberId, 5_000), later))
                    .isInstanceOf(InsufficientWalletBalanceException.class);

            assertThat(wallet.getBalance()).isEqualTo(won(3_000));
        }

        @Test
        void 다른_회원의_출금_요청으로는_출금할_수_없다() {
            Wallet wallet = walletWithBalance(20_000);
            WithdrawRequest othersRequest = withdrawRequest(UUID.randomUUID(), 10_000);

            assertThatThrownBy(() -> wallet.withdraw(UUID.randomUUID(), othersRequest, later))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("출금 요청자의 지갑이 아닙니다.");
            assertThat(wallet.getBalance()).isEqualTo(won(20_000));
        }

        @Test
        void 실패하지_않은_출금_요청은_환불할_수_없다() {
            Wallet wallet = walletWithBalance(10_000);
            WithdrawRequest processingRequest = withdrawRequest(memberId, 6_000);

            assertThatThrownBy(() -> wallet.refundWithdrawal(UUID.randomUUID(), processingRequest, later))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(wallet.getBalance()).isEqualTo(won(10_000));
        }

        @Test
        void 빼는_금액이_0원이면_뺄_수_없다() {
            Wallet wallet = walletWithBalance(3_000);

            assertThatThrownBy(() -> wallet.payOrder(UUID.randomUUID(), Money.ZERO, referenceId, later))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("낼 수 있는지 판단")
    class CanCover {

        @Test
        void 잔액이_금액_이상이면_낼_수_있다() {
            assertThat(walletWithBalance(1_000).canCover(won(1_000), Money.ZERO)).isTrue();
        }

        @Test
        void 잔액이_금액보다_적으면_낼_수_없다() {
            assertThat(walletWithBalance(999).canCover(won(1_000), Money.ZERO)).isFalse();
        }

        @Test
        void 곧_돌려받을_금액을_더해_충분하면_낼_수_있다() {
            assertThat(walletWithBalance(500).canCover(won(1_000), won(500))).isTrue();
        }
    }
}
