package com.goods.member.application.port.dto;

import java.time.Instant;
import java.util.UUID;

public record PasswordResetToken(
        String token,
        UUID memberId,
        String email,
        Instant createdAt
) {
}
