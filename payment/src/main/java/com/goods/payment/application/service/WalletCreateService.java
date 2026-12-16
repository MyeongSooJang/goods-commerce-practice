package com.goods.payment.application.service;

import com.goods.payment.application.dto.CreateWalletCommand;
import com.goods.payment.application.dto.CreateWalletResult;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.service.IdGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class WalletCreateService {

    private final WalletRepository walletRepository;
    private final IdGenerator idGenerator;

    @Transactional
    public CreateWalletResult createWallet(CreateWalletCommand command) {
        return walletRepository.findByMemberId(command.memberId())
                .map(wallet -> createResult(wallet, false))
                .orElseGet(() -> createNewWallet(command));
    }

    private CreateWalletResult createNewWallet(CreateWalletCommand command) {
        Wallet wallet = Wallet.create(idGenerator.generateUuid(), command.memberId(), command.createdAt());
        return createResult(walletRepository.save(wallet), true);
    }

    private CreateWalletResult createResult(Wallet wallet, boolean created) {
        return new CreateWalletResult(
                wallet.getId(),
                wallet.getMemberId(),
                wallet.getBalance(),
                created
        );
    }
}
