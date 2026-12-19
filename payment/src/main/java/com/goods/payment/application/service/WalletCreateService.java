package com.goods.payment.application.service;

import com.goods.payment.application.dto.CreateWalletCommand;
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
    public Wallet findOrCreateWallet(CreateWalletCommand command) {
        Wallet newWallet = Wallet.create(idGenerator.generateUuid(), command.memberId(), command.createdAt());
        return walletRepository.findOrCreateByMemberId(newWallet);
    }
}
