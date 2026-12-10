package com.goods.member.application.port;

import java.time.Duration;
import java.util.UUID;

/**
 * 로그아웃된 access token과 세션을 블랙리스트에 올린다.
 * 블랙리스트 확인은 gateway가 같은 저장소를 직접 읽어서 한다.
 */
public interface TokenBlacklistPort {

    void blacklistAccessToken(String accessTokenId, Duration ttl);

    void blacklistSession(UUID sessionId, Duration ttl);
}
