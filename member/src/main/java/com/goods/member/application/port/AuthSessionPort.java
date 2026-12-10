package com.goods.member.application.port;

import com.goods.member.application.dto.command.AuthSessionMetadata;
import com.goods.member.application.port.dto.AuthSession;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 로그인 세션과 세션마다 현재 유효한 refresh token id를 저장한다.
 */
public interface AuthSessionPort {

    void createSession(
            UUID memberId,
            UUID sessionId,
            String refreshTokenId,
            Duration ttl,
            AuthSessionMetadata metadata
    );

    Optional<AuthSession> findBySessionId(UUID sessionId);

    List<AuthSession> findSessionsByMemberId(UUID memberId);

    void updateRefreshTokenId(
        UUID sessionId,
        String refreshTokenId,
        Duration ttl,
        AuthSessionMetadata metadata
    );

    void deleteSession(UUID memberId, UUID sessionId);

    void deleteAllSessions(UUID memberId);

    Set<UUID> findSessionIdsByMemberId(UUID memberId);
}
