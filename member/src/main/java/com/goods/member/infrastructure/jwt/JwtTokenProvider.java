package com.goods.member.infrastructure.jwt;

import com.goods.member.application.port.AuthTokenPort;
import com.goods.member.domain.entity.Member;
import com.goods.member.application.port.dto.ParsedAccessToken;
import com.goods.member.application.port.dto.ParsedRefreshToken;
import com.goods.common.security.exception.InvalidTokenException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider implements AuthTokenPort {

    private static final String TOKEN_TYPE_CLAIM = "tokenType";
    private static final String MEMBER_ID_CLAIM = "memberId";
    private static final String SESSION_ID_CLAIM = "sessionId";
    private static final String EMAIL_CLAIM = "email";
    private static final String ROLE_CLAIM = "role";
    private static final String ACCESS = "ACCESS";
    private static final String REFRESH = "REFRESH";

    private final JwtProperties jwtProperties;
    private final SecretKey secretKey;

    public JwtTokenProvider(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        String secret = jwtProperties.secret();
        if (secret == null || secret.isBlank() || secret.contains("${")) {
            throw new IllegalStateException("member-service??JWT secret???ㅼ젙?섏? ?딆븯?듬땲??");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String createAccessToken(Member member, UUID sessionId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(jwtProperties.issuer())
                .subject(member.getMemberId().toString())
                .id(UUID.randomUUID().toString())
                .claim(MEMBER_ID_CLAIM, member.getMemberId().toString())
                .claim(SESSION_ID_CLAIM, sessionId.toString())
                .claim(EMAIL_CLAIM, member.getEmail())
                .claim(ROLE_CLAIM, member.getRole().name())
                .claim(TOKEN_TYPE_CLAIM, ACCESS)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(jwtProperties.accessExpiration())))
                .signWith(secretKey)
                .compact();
    }

    @Override
    public String createRefreshToken(Member member, UUID sessionId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(jwtProperties.issuer())
                .subject(member.getMemberId().toString())
                .id(UUID.randomUUID().toString())
                .claim(MEMBER_ID_CLAIM, member.getMemberId().toString())
                .claim(SESSION_ID_CLAIM, sessionId.toString())
                .claim(TOKEN_TYPE_CLAIM, REFRESH)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(jwtProperties.refreshExpiration())))
                .signWith(secretKey)
                .compact();
    }

    @Override
    public ParsedAccessToken parseAccessToken(String token) {
        Claims claims = parseClaims(token);
        if (!ACCESS.equals(claims.get(TOKEN_TYPE_CLAIM, String.class))) {
            throw new InvalidTokenException();
        }

        String memberId = claims.get(MEMBER_ID_CLAIM, String.class);
        String sessionId = claims.get(SESSION_ID_CLAIM, String.class);
        String tokenId = claims.getId();
        Date expiration = claims.getExpiration();
        if (memberId == null || sessionId == null || tokenId == null || tokenId.isBlank() || expiration == null) {
            throw new InvalidTokenException();
        }

        return new ParsedAccessToken(
                UUID.fromString(memberId),
                UUID.fromString(sessionId),
                tokenId,
                expiration.toInstant()
        );
    }

    @Override
    public ParsedRefreshToken parseRefreshToken(String token) {
        Claims claims = parseClaims(token);
        if (!REFRESH.equals(claims.get(TOKEN_TYPE_CLAIM, String.class))) {
            throw new InvalidTokenException();
        }

        String memberId = claims.get(MEMBER_ID_CLAIM, String.class);
        String sessionId = claims.get(SESSION_ID_CLAIM, String.class);
        String tokenId = claims.getId();
        if (memberId == null || sessionId == null || tokenId == null || tokenId.isBlank()) {
            throw new InvalidTokenException();
        }

        return new ParsedRefreshToken(
                UUID.fromString(memberId),
                UUID.fromString(sessionId),
                tokenId
        );
    }

    @Override
    public long getAccessExpiration() {
        return jwtProperties.accessExpiration();
    }

    @Override
    public long getRefreshExpiration() {
        return jwtProperties.refreshExpiration();
    }

    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception exception) {
            throw new InvalidTokenException();
        }
    }
}
