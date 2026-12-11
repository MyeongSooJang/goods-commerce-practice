package com.goods.payment.application.dto;

import java.util.UUID;

public record WithdrawCommand(
        UUID memberId,
        long amount,
        String bankAccount,
        String accountHolder
) {
}
