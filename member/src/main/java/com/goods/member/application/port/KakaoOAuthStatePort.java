package com.goods.member.application.port;

import com.goods.member.application.dto.result.KakaoOAuthResult;
import com.goods.member.application.port.dto.KakaoOAuthAuthorizeState;
import com.goods.member.application.port.dto.KakaoOAuthPendingLink;
import java.time.Duration;
import java.util.Optional;

public interface KakaoOAuthStatePort {

    Optional<String> createAuthorizeState(KakaoOAuthAuthorizeState authorizeState, Duration ttl);

    Optional<KakaoOAuthAuthorizeState> consumeAuthorizeState(String state);

    Optional<String> createPendingLink(KakaoOAuthPendingLink pendingLink, Duration ttl);

    Optional<KakaoOAuthPendingLink> consumePendingLink(String linkToken);

    Optional<String> createOAuthResult(KakaoOAuthResult result, Duration ttl);

    Optional<KakaoOAuthResult> consumeOAuthResult(String resultKey);
}
