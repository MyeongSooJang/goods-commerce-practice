package com.goods.member.application.port;

import com.goods.member.application.port.dto.PasswordResetToken;
import java.time.Duration;
import java.util.Optional;

public interface PasswordResetTokenPort {

    Optional<String> create(PasswordResetToken passwordResetToken, Duration ttl);

    Optional<PasswordResetToken> find(String token);

    void delete(String token);
}
