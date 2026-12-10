package com.goods.member.application.port;

import com.goods.member.application.port.dto.EmailVerificationAutoLoginToken;
import java.time.Duration;
import java.util.Optional;

/**
 * 이메일 인증 직후 자동 로그인에 쓰는 일회용 토큰을 저장한다.
 */
public interface EmailVerificationAutoLoginTokenPort {

    Optional<String> create(EmailVerificationAutoLoginToken token, Duration ttl);

    /** 토큰을 꺼내면서 지운다. 같은 토큰은 한 번만 쓸 수 있다. */
    Optional<EmailVerificationAutoLoginToken> consume(String token);
}
