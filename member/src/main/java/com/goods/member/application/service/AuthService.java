package com.goods.member.application.service;

import com.goods.member.application.dto.command.AuthSessionMetadata;
import com.goods.member.application.dto.command.LoginCommand;
import com.goods.member.application.dto.command.TokenRefreshCommand;
import com.goods.member.application.dto.result.AuthSessionListResult;
import com.goods.member.application.dto.result.AuthSessionResult;
import com.goods.member.application.dto.result.AuthTokenResult;
import com.goods.member.domain.repository.MemberRepository;
import com.goods.member.domain.exception.EmailVerificationRequiredException;
import com.goods.member.domain.exception.InvalidLoginException;
import com.goods.member.domain.exception.MemberRestrictedException;
import com.goods.member.domain.exception.MemberWithdrawnException;
import com.goods.member.domain.exception.RefreshTokenNotFoundException;
import com.goods.member.domain.entity.Member;
import com.goods.member.domain.entity.MemberRestriction;
import com.goods.member.domain.enumtype.MemberStatus;
import com.goods.member.application.port.dto.AuthSession;
import com.goods.member.application.port.dto.ParsedAccessToken;
import com.goods.member.application.port.dto.ParsedRefreshToken;
import com.goods.member.application.port.AuthSessionPort;
import com.goods.member.application.port.TokenBlacklistPort;
import com.goods.member.application.port.AuthTokenPort;
import com.goods.common.security.exception.InvalidTokenException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthTokenPort authTokenPort;
    private final AuthSessionPort authSessionPort;
    private final TokenBlacklistPort tokenBlacklistPort;
    private final MemberRestrictionService memberRestrictionService;

    public AuthTokenResult login(LoginCommand command, AuthSessionMetadata metadata) {
        validateLoginCommand(command);

        String email = normalizeRequired(command.email(), "email");
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(InvalidLoginException::new);

        if (!passwordEncoder.matches(normalizeRequired(command.password(), "password"), member.getPassword())) {
            throw new InvalidLoginException();
        }

        validateActiveMember(member);
        validateLoginRestriction(member);

        return issueLoginResponse(member, metadata);
    }

    public AuthTokenResult login(Member member, AuthSessionMetadata metadata) {
        validateActiveMember(member);
        validateLoginRestriction(member);
        return issueLoginResponse(member, metadata);
    }

    public AuthTokenResult refresh(TokenRefreshCommand command, AuthSessionMetadata metadata) {
        validateRefreshCommand(command);

        String refreshToken = normalizeRequired(command.refreshToken(), "refreshToken");
        ParsedRefreshToken parsedRefreshToken = authTokenPort.parseRefreshToken(refreshToken);

        MemberRestriction memberRestriction = memberRestrictionService.getActiveLoginRestriction(
                parsedRefreshToken.memberId(),
                LocalDateTime.now()
        );
        if (memberRestriction != null) {
            throw new MemberRestrictedException(memberRestriction.getEndAt());
        }

        AuthSession authSession = authSessionPort.findBySessionId(parsedRefreshToken.sessionId())
                .orElseThrow(RefreshTokenNotFoundException::new);

        if (!Objects.equals(authSession.memberId(), parsedRefreshToken.memberId())
                || !Objects.equals(authSession.refreshTokenId(), parsedRefreshToken.refreshTokenId())) {
            authSessionPort.deleteSession(parsedRefreshToken.memberId(), parsedRefreshToken.sessionId());
            throw new InvalidTokenException();
        }

        Member member = memberRepository.findById(parsedRefreshToken.memberId())
                .orElseThrow(InvalidTokenException::new);
        validateActiveMember(member);

        String newAccessToken = authTokenPort.createAccessToken(member, parsedRefreshToken.sessionId());
        String newRefreshToken = authTokenPort.createRefreshToken(member, parsedRefreshToken.sessionId());
        ParsedRefreshToken rotatedRefreshToken = authTokenPort.parseRefreshToken(newRefreshToken);
        authSessionPort.updateRefreshTokenId(
                parsedRefreshToken.sessionId(),
                rotatedRefreshToken.refreshTokenId(),
                Duration.ofMillis(authTokenPort.getRefreshExpiration()),
                metadataOrEmpty(metadata)
        );

        return new AuthTokenResult(
                newAccessToken,
                newRefreshToken,
                "Bearer",
                authTokenPort.getAccessExpiration(),
                authTokenPort.getRefreshExpiration(),
                parsedRefreshToken.sessionId()
        );
    }

    public AuthSessionListResult getSessions(UUID memberId, UUID currentSessionId) {
        List<AuthSessionResult> sessions = authSessionPort.findSessionsByMemberId(memberId).stream()
                .sorted(Comparator.comparing(AuthSession::lastAccessedAt).reversed()
                        .thenComparing(AuthSession::createdAt, Comparator.reverseOrder()))
                .map(session -> new AuthSessionResult(
                        session.sessionId(),
                        session.createdAt(),
                        session.lastAccessedAt(),
                        session.lastRefreshedAt(),
                        session.userAgent(),
                        session.ipAddress(),
                        Objects.equals(session.sessionId(), currentSessionId)
                ))
                .toList();
        return new AuthSessionListResult(sessions);
    }

    public void logoutSession(
        String accessToken, 
        UUID memberId, 
        UUID currentSessionId, 
        UUID targetSessionId
    ) {
        if (Objects.equals(currentSessionId, targetSessionId)) {
            logoutCurrentSession(accessToken);
            return;
        }

        AuthSession authSession = authSessionPort.findBySessionId(targetSessionId)
                .orElseThrow(RefreshTokenNotFoundException::new);

        if (!Objects.equals(authSession.memberId(), memberId)) {
            throw new RefreshTokenNotFoundException();
        }

        authSessionPort.deleteSession(memberId, targetSessionId);
        tokenBlacklistPort.blacklistSession(
                targetSessionId,
                Duration.ofMillis(authTokenPort.getRefreshExpiration())
        );
    }

    public void logoutCurrentSession(String accessToken) {
        ParsedAccessToken parsedAccessToken = parseRequiredAccessToken(accessToken);
        authSessionPort.deleteSession(parsedAccessToken.memberId(), parsedAccessToken.sessionId());
        tokenBlacklistPort.blacklistAccessToken(
                parsedAccessToken.accessTokenId(),
                remainingTtl(parsedAccessToken.expiresAt())
        );
        tokenBlacklistPort.blacklistSession(
                parsedAccessToken.sessionId(),
                Duration.ofMillis(authTokenPort.getRefreshExpiration())
        );
    }

    public void logoutAllSessions(String accessToken) {
        ParsedAccessToken parsedAccessToken = parseRequiredAccessToken(accessToken);
        Set<UUID> sessionIds = authSessionPort.findSessionIdsByMemberId(parsedAccessToken.memberId());
        for (UUID sessionId : sessionIds) {
            tokenBlacklistPort.blacklistSession(
                    sessionId,
                    Duration.ofMillis(authTokenPort.getRefreshExpiration())
            );
        }
        authSessionPort.deleteAllSessions(parsedAccessToken.memberId());
        tokenBlacklistPort.blacklistAccessToken(
                parsedAccessToken.accessTokenId(),
                remainingTtl(parsedAccessToken.expiresAt())
        );
    }

    public void logout(UUID memberId) {
        authSessionPort.deleteAllSessions(memberId);
    }

    private ParsedAccessToken parseRequiredAccessToken(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Authorization 헤더는 필수입니다.");
        }
        String token = accessToken.startsWith("Bearer ") ? accessToken.substring(7) : accessToken;
        return authTokenPort.parseAccessToken(token);
    }

    private Duration remainingTtl(Instant expiresAt) {
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    private void validateLoginCommand(LoginCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("로그인 요청 본문은 필수입니다.");
        }
    }

    private void validateRefreshCommand(TokenRefreshCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("토큰 재발급 요청 본문은 필수입니다.");
        }
    }

    private String normalizeRequired(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + "은(는) 필수입니다.");
        }
        return value.trim();
    }

    private void validateLoginRestriction(Member member) {
        MemberRestriction memberRestriction = memberRestrictionService.getActiveLoginRestriction(
                member.getMemberId(),
                LocalDateTime.now()
        );
        if (memberRestriction != null) {
            throw new MemberRestrictedException(memberRestriction.getEndAt());
        }
    }

    private void validateActiveMember(Member member) {
        if (member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new MemberWithdrawnException();
        }

        if (!member.isActive()) {
            throw new EmailVerificationRequiredException();
        }
    }

    private AuthTokenResult issueLoginResponse(Member member, AuthSessionMetadata metadata) {
        UUID sessionId = UUID.randomUUID();
        String accessToken = authTokenPort.createAccessToken(member, sessionId);
        String refreshToken = authTokenPort.createRefreshToken(member, sessionId);
        ParsedRefreshToken parsedRefreshToken = authTokenPort.parseRefreshToken(refreshToken);

        authSessionPort.createSession(
                member.getMemberId(),
                sessionId,
                parsedRefreshToken.refreshTokenId(),
                Duration.ofMillis(authTokenPort.getRefreshExpiration()),
                metadataOrEmpty(metadata)
        );

        return new AuthTokenResult(
                accessToken,
                refreshToken,
                "Bearer",
                authTokenPort.getAccessExpiration(),
                authTokenPort.getRefreshExpiration(),
                sessionId
        );
    }

    private AuthSessionMetadata metadataOrEmpty(AuthSessionMetadata metadata) {
        return metadata == null ? AuthSessionMetadata.empty() : metadata;
    }
}

