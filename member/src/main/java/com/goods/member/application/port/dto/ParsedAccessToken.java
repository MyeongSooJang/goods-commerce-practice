package com.goods.member.application.port.dto;

import java.time.Instant;
import java.util.UUID;

public record ParsedAccessToken(
        UUID memberId,
        UUID sessionId,
        String accessTokenId,
        Instant expiresAt
) {
}
