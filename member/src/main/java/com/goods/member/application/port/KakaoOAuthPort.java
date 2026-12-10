package com.goods.member.application.port;

import com.goods.member.application.port.dto.KakaoUserProfile;

/**
 * 카카오 OAuth 서버와 통신한다.
 */
public interface KakaoOAuthPort {

    String buildAuthorizeUrl(String state);

    /** 인가 코드를 access token으로 바꾼다. 응답이 비어 있으면 null을 반환한다. */
    String exchangeCodeForAccessToken(String code);

    /** 카카오 사용자 프로필을 조회한다. 응답이 비어 있으면 null을 반환한다. */
    KakaoUserProfile fetchUserProfile(String accessToken);
}
