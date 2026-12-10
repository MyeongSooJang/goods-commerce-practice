package com.goods.member.application.port.dto;

import java.time.Instant;
import java.util.UUID;

public record EmailVerificationAutoLoginToken(
        String token,
        UUID memberId,
        Instant createdAt
) {
}
