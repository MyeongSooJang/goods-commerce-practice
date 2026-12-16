package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goods.payment.application.dto.CreateWalletCommand;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.service.IdGenerator;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletCreateServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2024, 1, 1, 12, 0, 0);

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private IdGenerator idGenerator;

    @InjectMocks
    private WalletCreateService walletCreateService;

    @Test
    void 지갑이_이미_있으면_새로_만들지_않고_그_지갑을_돌려준다() {
        UUID memberId = UUID.randomUUID();
        Wallet existingWallet = WalletFixture.withBalance(UUID.randomUUID(), memberId, 5_000L, NOW);
        given(walletRepository.findByMemberId(memberId)).willReturn(Optional.of(existingWallet));

        Wallet wallet = walletCreateService.findOrCreateWallet(new CreateWalletCommand(memberId, NOW));

        assertThat(wallet).isSameAs(existingWallet);
        verify(walletRepository, never()).createIfAbsent(any(Wallet.class));
    }

    @Test
    void 지갑이_없으면_잔액_0원으로_만들고_다시_조회해_돌려준다() {
        UUID memberId = UUID.randomUUID();
        UUID walletId = UUID.randomUUID();
        Wallet createdWallet = WalletFixture.withBalance(walletId, memberId, 0L, NOW);
        given(idGenerator.generateUuid()).willReturn(walletId);
        given(walletRepository.findByMemberId(memberId))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(createdWallet));

        Wallet wallet = walletCreateService.findOrCreateWallet(new CreateWalletCommand(memberId, NOW));

        ArgumentCaptor<Wallet> captor = ArgumentCaptor.forClass(Wallet.class);
        verify(walletRepository).createIfAbsent(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(walletId);
        assertThat(captor.getValue().getMemberId()).isEqualTo(memberId);
        assertThat(captor.getValue().getBalance()).isEqualTo(Money.ZERO);
        assertThat(captor.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(wallet).isSameAs(createdWallet);
    }

    @Test
    void 만든_뒤에도_지갑을_찾을_수_없으면_예외가_발생한다() {
        UUID memberId = UUID.randomUUID();
        given(idGenerator.generateUuid()).willReturn(UUID.randomUUID());
        given(walletRepository.findByMemberId(memberId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> walletCreateService.findOrCreateWallet(new CreateWalletCommand(memberId, NOW)))
                .isInstanceOf(WalletNotFoundException.class);
    }
}
