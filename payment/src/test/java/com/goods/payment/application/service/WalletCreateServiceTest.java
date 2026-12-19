package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

import com.goods.payment.application.dto.CreateWalletCommand;
import com.goods.payment.application.service.fake.InMemoryWalletRepository;
import com.goods.payment.application.service.fake.SequentialIdGenerator;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.repository.WalletRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WalletCreateServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2024, 1, 1, 12, 0, 0);

    private final InMemoryWalletRepository walletRepository = new InMemoryWalletRepository();
    private final SequentialIdGenerator idGenerator = new SequentialIdGenerator();
    private final WalletCreateService walletCreateService = new WalletCreateService(walletRepository, idGenerator);

    @Test
    void 지갑이_이미_있으면_새로_만들지_않고_그_지갑을_돌려준다() {
        UUID memberId = UUID.randomUUID();
        Wallet existingWallet = WalletFixture.withBalance(UUID.randomUUID(), memberId, 5_000L, NOW);
        walletRepository.save(existingWallet);

        Wallet wallet = walletCreateService.findOrCreateWallet(new CreateWalletCommand(memberId, NOW));

        assertThat(wallet).isSameAs(existingWallet);
        assertThat(walletRepository.all()).hasSize(1);
    }

    @Test
    void 지갑이_없으면_잔액_0원으로_만들어_돌려준다() {
        UUID memberId = UUID.randomUUID();

        Wallet wallet = walletCreateService.findOrCreateWallet(new CreateWalletCommand(memberId, NOW));

        assertThat(wallet.getMemberId()).isEqualTo(memberId);
        assertThat(wallet.getBalance()).isEqualTo(Money.ZERO);
        assertThat(wallet.getCreatedAt()).isEqualTo(NOW);
        assertThat(walletRepository.findByMemberId(memberId)).containsSame(wallet);
    }

    @Test
    void 만든_뒤에도_지갑을_찾을_수_없으면_예외가_발생한다() {
        UUID memberId = UUID.randomUUID();
        WalletRepository repository = mock(WalletRepository.class, CALLS_REAL_METHODS);
        willReturn(Optional.empty()).given(repository).findByMemberId(memberId);
        WalletCreateService service = new WalletCreateService(repository, idGenerator);

        assertThatThrownBy(() -> service.findOrCreateWallet(new CreateWalletCommand(memberId, NOW)))
                .isInstanceOf(WalletNotFoundException.class);
    }
}
