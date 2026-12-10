package com.goods.member.application.port;

import com.goods.member.application.port.dto.ParsedAccessToken;
import com.goods.member.application.port.dto.ParsedRefreshToken;
import com.goods.member.domain.entity.Member;
import java.util.UUID;

/**
 * 로그인 토큰(access/refresh)을 발급하고 해석한다.
 * 토큰 형식과 서명 방식은 구현체가 정한다.
 */
public interface AuthTokenPort {

    String createAccessToken(Member member, UUID sessionId);

    String createRefreshToken(Member member, UUID sessionId);

    /** 서명·만료·토큰 종류가 맞지 않으면 {@code InvalidTokenException}을 던진다. */
    ParsedAccessToken parseAccessToken(String token);

    /** 서명·만료·토큰 종류가 맞지 않으면 {@code InvalidTokenException}을 던진다. */
    ParsedRefreshToken parseRefreshToken(String token);

    long getAccessExpiration();

    long getRefreshExpiration();
}
