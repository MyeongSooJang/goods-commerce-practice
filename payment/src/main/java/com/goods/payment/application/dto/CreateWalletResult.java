package com.goods.payment.application.dto;

import com.goods.payment.domain.model.Money;
import java.util.UUID;

public record CreateWalletResult(
        UUID walletId,
        UUID memberId,
        Money balance,
        boolean created
) {
}
