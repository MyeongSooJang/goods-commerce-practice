package com.goods.member.application.service;

import com.goods.member.application.dto.command.AccountVerificationConfirmCommand;
import com.goods.member.application.dto.command.AccountVerificationCreateCommand;
import com.goods.member.application.dto.command.AuthSessionMetadata;
import com.goods.member.application.dto.result.AccountVerificationCancelResult;
import com.goods.member.application.dto.result.AccountVerificationConfirmResult;
import com.goods.member.application.dto.result.AccountVerificationCurrentResult;
import com.goods.member.application.dto.result.AccountVerificationSendResult;
import com.goods.member.domain.repository.MemberRepository;
import com.goods.member.application.port.MemberEventPort;
import com.goods.member.domain.exception.AccountVerificationAttemptLimitExceededException;
import com.goods.member.domain.exception.AccountVerificationNotAllowedException;
import com.goods.member.domain.exception.AccountVerificationNotFoundException;
import com.goods.member.domain.exception.AccountVerificationResendLimitExceededException;
import com.goods.member.domain.exception.ExpiredAccountVerificationException;
import com.goods.member.domain.exception.InvalidAccountVerificationCodeException;
import com.goods.member.config.AccountVerificationProperties;
import com.goods.member.domain.entity.Member;
import com.goods.member.domain.enumtype.AccountVerificationStatus;
import com.goods.member.application.port.AccountEncryptionPort;
import com.goods.member.application.port.dto.AccountVerificationSession;
import com.goods.member.application.port.AccountVerificationSessionPort;
import com.goods.member.application.port.dto.ParsedRefreshToken;
import com.goods.member.application.port.AuthSessionPort;
import com.goods.member.application.port.dto.SellerDraft;
import com.goods.member.application.port.SellerDraftPort;
import com.goods.member.application.port.AuthTokenPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountVerificationService {

    private static final Duration LOCK_TTL = Duration.ofSeconds(5);

    private final MemberRepository memberRepository;
    private final AccountVerificationSessionPort accountVerificationSessionPort;
    private final SellerDraftPort sellerDraftPort;
    private final AccountEncryptionPort accountEncryptionPort;
    private final SellerPromotionService sellerPromotionService;
    private final AuthTokenPort authTokenPort;
    private final AuthSessionPort authSessionPort;
    private final AccountVerificationProperties properties;
    private final MemberEventPort memberEventPort;

    @Transactional
    public AccountVerificationSendResult createAccountVerification(
            UUID memberId,
            AccountVerificationCreateCommand command
    ) {
        Member member = getMember(memberId);
        validateCreateRequest(command);

        cleanupExistingCurrentSession(memberId);

        LocalDateTime now = LocalDateTime.now();
        String draftId = generateDraftId();
        String sessionId = generateSessionId();
        String verificationCode = generateVerificationCode();
        String codeHash = hashCode(verificationCode);
        String normalizedAccount = normalizeAccountNumber(command.accountNumber());
        String maskedAccountNumber = maskAccountNumber(normalizedAccount);
        LocalDateTime expiresAt = now.plus(properties.expiration());

        String encryptedAccountNumber = accountEncryptionPort.encrypt(normalizedAccount);
        SellerDraft draft = SellerDraft.create(
                draftId,
                member.getMemberId(),
                sessionId,
                normalizeRequired(command.bankName(), "bankName"),
                encryptedAccountNumber,
                maskedAccountNumber,
                now
        );

        sellerDraftPort.saveDraft(draft, properties.expiration());
        sellerDraftPort.saveCurrentDraft(memberId, draftId, properties.expiration());

        AccountVerificationSession session = AccountVerificationSession.create(
                sessionId,
                member.getMemberId(),
                draftId,
                codeHash,
                now,
                expiresAt
        );

        try {
            accountVerificationSessionPort.saveSession(session, properties.expiration());
            accountVerificationSessionPort.saveCurrentSession(memberId, sessionId, properties.expiration());
        } catch (RuntimeException exception) {
            sellerDraftPort.deleteDraft(draftId);
            sellerDraftPort.deleteCurrentDraft(memberId);
            throw exception;
        }

        return new AccountVerificationSendResult(
                sessionId,
                session.getStatus().name(),
                draft.getAccountNumberMasked(),
                verificationCode,
                expiresAt,
                session.getAttemptCount(),
                session.getResendCount()
        );
    }

    @Transactional
    public AccountVerificationConfirmResult confirmAccountVerification(
            UUID memberId,
            UUID authSessionId,
            String sessionId,
            AccountVerificationConfirmCommand command
    ) {
        validateConfirmRequest(sessionId, command);
        acquireLockOrThrow(sessionId);
        try {
            AccountVerificationSession session = getOwnedSession(memberId, sessionId);
            LocalDateTime now = LocalDateTime.now();

            if (session.isExpired(now)) {
                expireSession(session, "SESSION_EXPIRED");
                accountVerificationSessionPort.saveSession(session, Duration.ZERO);
                throw new ExpiredAccountVerificationException();
            }

            if (session.isVerified()) {
                sellerPromotionService.promoteAfterAccountVerified(memberId, sessionId);
                return buildConfirmResponse(session, issuePromotedTokens(memberId, authSessionId));
            }

            if (!session.canConfirm()) {
                throw new AccountVerificationNotAllowedException("계좌 인증 세션은 확인 처리할 수 없습니다.");
            }

            String normalizedCode = normalizeRequired(command.code(), "code");
            if (!session.getCodeHash().equals(hashCode(normalizedCode))) {
                session.markFailed("계좌 인증 코드가 일치하지 않습니다.");
                if (session.getAttemptCount() >= properties.maxAttempts()) {
                    session.markExpired("ATTEMPT_LIMIT_EXCEEDED");
                    accountVerificationSessionPort.saveSession(session, Duration.ZERO);
                    memberEventPort.publishAccountVerificationFailed(
                            memberId,
                            session.getSessionId(),
                            "ATTEMPT_LIMIT_EXCEEDED"
                    );
                    throw new AccountVerificationAttemptLimitExceededException();
                }
                accountVerificationSessionPort.saveSession(session, properties.expiration());
                throw new InvalidAccountVerificationCodeException();
            }

            session.markVerified(now);
            accountVerificationSessionPort.saveSession(session, properties.expiration());
            sellerPromotionService.promoteAfterAccountVerified(memberId, sessionId);
            return buildConfirmResponse(session, issuePromotedTokens(memberId, authSessionId));
        } finally {
            accountVerificationSessionPort.releaseLock(sessionId);
        }
    }

    public AccountVerificationCurrentResult getCurrentAccountVerification(UUID memberId) {
        getMember(memberId);
        Optional<String> currentSessionId = accountVerificationSessionPort.findCurrentSessionId(memberId);
        if (currentSessionId.isEmpty()) {
            return emptyCurrentResponse();
        }

        Optional<AccountVerificationSession> session = accountVerificationSessionPort.findSession(currentSessionId.get());
        if (session.isEmpty()) {
            accountVerificationSessionPort.deleteCurrentSession(memberId);
            sellerDraftPort.deleteCurrentDraft(memberId);
            return emptyCurrentResponse();
        }

        AccountVerificationSession current = session.get();
        if (current.isExpired(LocalDateTime.now()) && current.getStatus() == AccountVerificationStatus.PENDING) {
            expireSession(current, "SESSION_EXPIRED");
            accountVerificationSessionPort.saveSession(current, Duration.ZERO);
        }

        return buildCurrentResponse(current);
    }

    @Transactional
    public AccountVerificationSendResult resendAccountVerification(UUID memberId, String sessionId) {
        acquireLockOrThrow(sessionId);
        try {
            AccountVerificationSession session = getOwnedSession(memberId, sessionId);
            LocalDateTime now = LocalDateTime.now();

            if (session.isExpired(now)) {
                expireSession(session, "SESSION_EXPIRED");
                accountVerificationSessionPort.saveSession(session, Duration.ZERO);
                throw new ExpiredAccountVerificationException();
            }
            if (!session.canResend()) {
                throw new AccountVerificationNotAllowedException("계좌 인증 세션은 재전송할 수 없습니다.");
            }
            if (session.getResendCount() >= properties.maxResendCount()) {
                throw new AccountVerificationResendLimitExceededException();
            }

            SellerDraft draft = getDraftBySession(session);
            String verificationCode = generateVerificationCode();
            String codeHash = hashCode(verificationCode);
            LocalDateTime expiresAt = now.plus(properties.expiration());
            session.resend(codeHash, now, expiresAt);
            accountVerificationSessionPort.saveSession(session, properties.expiration());
            accountVerificationSessionPort.saveCurrentSession(memberId, sessionId, properties.expiration());

            return new AccountVerificationSendResult(
                    session.getSessionId(),
                    session.getStatus().name(),
                    draft == null ? null : draft.getAccountNumberMasked(),
                    verificationCode,
                    session.getExpiresAt(),
                    session.getAttemptCount(),
                    session.getResendCount()
            );
        } finally {
            accountVerificationSessionPort.releaseLock(sessionId);
        }
    }

    @Transactional
    public AccountVerificationCancelResult cancelAccountVerification(UUID memberId, String sessionId) {
        acquireLockOrThrow(sessionId);
        try {
            AccountVerificationSession session = getOwnedSession(memberId, sessionId);
            LocalDateTime now = LocalDateTime.now();
            session.markCancelled(now);
            accountVerificationSessionPort.saveSession(session, properties.expiration());
            sellerDraftPort.deleteDraft(session.getDraftId());
            sellerDraftPort.deleteCurrentDraft(memberId);
            return new AccountVerificationCancelResult(
                    session.getSessionId(),
                    session.getStatus().name(),
                    session.getCancelledAt()
            );
        } finally {
            accountVerificationSessionPort.releaseLock(sessionId);
        }
    }

    private void cleanupExistingCurrentSession(UUID memberId) {
        Optional<String> currentSessionId = accountVerificationSessionPort.findCurrentSessionId(memberId);
        if (currentSessionId.isPresent()) {
            accountVerificationSessionPort.findSession(currentSessionId.get()).ifPresent(session ->
                    sellerDraftPort.deleteDraft(session.getDraftId())
            );
            accountVerificationSessionPort.deleteCurrentSession(memberId);
            accountVerificationSessionPort.deleteSession(currentSessionId.get());
        }

        Optional<String> currentDraftId = sellerDraftPort.findCurrentDraftId(memberId);
        currentDraftId.ifPresent(sellerDraftPort::deleteDraft);
        sellerDraftPort.deleteCurrentDraft(memberId);
    }

    private AccountVerificationSession getOwnedSession(UUID memberId, String sessionId) {
        AccountVerificationSession session = accountVerificationSessionPort.findSession(sessionId)
                .orElseThrow(AccountVerificationNotFoundException::new);
        if (!session.belongsTo(memberId)) {
            throw new AccountVerificationNotAllowedException("계좌 인증 세션이 현재 회원에게 속하지 않습니다.");
        }
        return session;
    }

    private Member getMember(UUID memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));
    }

    private AccountVerificationCurrentResult emptyCurrentResponse() {
        return new AccountVerificationCurrentResult(
                null,
                AccountVerificationStatus.NONE.name(),
                null,
                null,
                null,
                0,
                0
        );
    }

    private AccountVerificationCurrentResult buildCurrentResponse(AccountVerificationSession session) {
        Optional<SellerDraft> draft = getDraftBySessionOptional(session);
        return new AccountVerificationCurrentResult(
                session.getSessionId(),
                session.getStatus().name(),
                draft.map(SellerDraft::getBankName).orElse(null),
                draft.map(SellerDraft::getAccountNumberMasked).orElse(null),
                session.getExpiresAt(),
                session.getAttemptCount(),
                session.getResendCount()
        );
    }

    private AccountVerificationConfirmResult buildConfirmResponse(
            AccountVerificationSession session,
            AccountVerificationConfirmResult.AuthTokens authTokens
    ) {
        return new AccountVerificationConfirmResult(
                session.getSessionId(),
                true,
                session.getStatus().name(),
                session.getVerifiedAt(),
                session.getAttemptCount(),
                authTokens
        );
    }

    private AccountVerificationConfirmResult.AuthTokens issuePromotedTokens(UUID memberId, UUID authSessionId) {
        Member member = getMember(memberId);
        String accessToken = authTokenPort.createAccessToken(member, authSessionId);
        String refreshToken = authTokenPort.createRefreshToken(member, authSessionId);
        ParsedRefreshToken parsedRefreshToken = authTokenPort.parseRefreshToken(refreshToken);
        Duration refreshTtl = Duration.ofMillis(authTokenPort.getRefreshExpiration());

        if (authSessionPort.findBySessionId(authSessionId).isPresent()) {
            authSessionPort.updateRefreshTokenId(
                    authSessionId,
                    parsedRefreshToken.refreshTokenId(),
                    refreshTtl,
                    AuthSessionMetadata.empty()
            );
        } else {
            authSessionPort.createSession(
                    memberId,
                    authSessionId,
                    parsedRefreshToken.refreshTokenId(),
                    refreshTtl,
                    AuthSessionMetadata.empty()
            );
        }

        return new AccountVerificationConfirmResult.AuthTokens(
                accessToken,
                refreshToken,
                "Bearer",
                authTokenPort.getAccessExpiration(),
                authTokenPort.getRefreshExpiration(),
                authSessionId
        );
    }

    private Optional<SellerDraft> getDraftBySessionOptional(AccountVerificationSession session) {
        return sellerDraftPort.findDraft(session.getDraftId());
    }

    private SellerDraft getDraftBySession(AccountVerificationSession session) {
        return sellerDraftPort.findDraft(session.getDraftId()).orElse(null);
    }

    private void validateCreateRequest(AccountVerificationCreateCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("계좌 인증 요청 본문은 필수입니다.");
        }
    }

    private void validateConfirmRequest(String sessionId, AccountVerificationConfirmCommand command) {
        normalizeRequired(sessionId, "sessionId");
        if (command == null) {
            throw new IllegalArgumentException("확인 요청 본문은 필수입니다.");
        }
    }

    private String generateSessionId() {
        return "av_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String generateDraftId() {
        return "ad_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String generateVerificationCode() {
        return String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private String hashCode(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다.", exception);
        }
    }

    private void acquireLockOrThrow(String sessionId) {
        if (!accountVerificationSessionPort.acquireLock(sessionId, LOCK_TTL)) {
            throw new AccountVerificationNotAllowedException("다른 계좌 인증 요청이 이미 진행 중입니다.");
        }
    }

    private String normalizeRequired(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + "은(는) 필수입니다.");
        }
        return value.trim();
    }

    private String normalizeAccountNumber(String accountNumber) {
        String normalized = normalizeRequired(accountNumber, "accountNumber").replace("-", "").replace(" ", "");
        if (!normalized.matches("\\d{6,20}")) {
            throw new IllegalArgumentException("accountNumber는 숫자만 포함해야 하고 6자 이상 20자 이하여야 합니다.");
        }
        return normalized;
    }

    private String maskAccountNumber(String normalizedAccountNumber) {
        int length = normalizedAccountNumber.length();
        if (length <= 4) {
            return "****";
        }
        if (length <= 8) {
            return normalizedAccountNumber.substring(0, 2) + "****" + normalizedAccountNumber.substring(length - 2);
        }
        return normalizedAccountNumber.substring(0, 3) + "-****-" + normalizedAccountNumber.substring(length - 4);
    }

    private void expireSession(AccountVerificationSession session, String reason) {
        if (session.getStatus() == AccountVerificationStatus.EXPIRED) {
            return;
        }

        session.markExpired(reason);
        memberEventPort.publishAccountVerificationExpired(
                session.getMemberId(),
                session.getSessionId(),
                reason
        );
    }
}
