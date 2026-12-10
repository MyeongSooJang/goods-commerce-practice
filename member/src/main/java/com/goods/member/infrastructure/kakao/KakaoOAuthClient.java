package com.goods.member.infrastructure.kakao;

import com.goods.member.application.port.KakaoOAuthPort;
import com.goods.member.application.port.dto.KakaoUserProfile;
import com.goods.member.config.KakaoOAuthProperties;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@RequiredArgsConstructor
public class KakaoOAuthClient implements KakaoOAuthPort {

    private final KakaoOAuthProperties kakaoOAuthProperties;
    private final RestClient restClient = RestClient.create();

    @Override
    public String buildAuthorizeUrl(String state) {
        return UriComponentsBuilder.fromUriString(kakaoOAuthProperties.authorizeUri())
                .queryParam("client_id", kakaoOAuthProperties.clientId())
                .queryParam("redirect_uri", kakaoOAuthProperties.redirectUri())
                .queryParam("response_type", "code")
                .queryParam("state", state)
                .build(true)
                .toUriString();
    }

    @Override
    public String exchangeCodeForAccessToken(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", kakaoOAuthProperties.clientId());
        form.add("client_secret", kakaoOAuthProperties.clientSecret());
        form.add("redirect_uri", kakaoOAuthProperties.redirectUri());
        form.add("code", code);

        KakaoTokenResponse tokenResponse = restClient.post()
                .uri(URI.create(kakaoOAuthProperties.tokenUri()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(KakaoTokenResponse.class);
        return tokenResponse == null ? null : tokenResponse.accessToken();
    }

    @Override
    public KakaoUserProfile fetchUserProfile(String accessToken) {
        KakaoUserProfileResponse response = restClient.get()
                .uri(URI.create(kakaoOAuthProperties.userInfoUri()))
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(KakaoUserProfileResponse.class);
        if (response == null) {
            return null;
        }
        return toKakaoUserProfile(response);
    }

    private KakaoUserProfile toKakaoUserProfile(KakaoUserProfileResponse response) {
        KakaoUserProfileResponse.KakaoAccount account = response.kakaoAccount();
        KakaoUserProfileResponse.KakaoProfile profile = account == null ? null : account.profile();
        return new KakaoUserProfile(
                response.id(),
                account == null ? null : account.email(),
                profile == null ? null : profile.nickname(),
                profile == null ? null : profile.profileImageUrl()
        );
    }
}
