package com.goods.member.application.port.dto;

import java.util.UUID;

public record ParsedRefreshToken(
        UUID memberId,
        UUID sessionId,
        String refreshTokenId
) {
}
