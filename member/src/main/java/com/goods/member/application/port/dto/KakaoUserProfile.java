package com.goods.member.application.port.dto;

/**
 * 카카오에서 조회한 사용자 프로필. 카카오 계정 정보가 없으면 email·nickname·profileImageUrl은 null이다.
 */
public record KakaoUserProfile(
        Long id,
        String email,
        String nickname,
        String profileImageUrl
) {
}
