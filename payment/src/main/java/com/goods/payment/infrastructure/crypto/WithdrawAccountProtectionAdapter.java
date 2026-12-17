package com.goods.payment.infrastructure.crypto;

import com.goods.payment.application.port.WithdrawAccountProtectionPort;
import com.goods.payment.domain.model.BankAccount;
import com.goods.payment.domain.model.ProtectedBankAccount;
import com.goods.payment.infrastructure.config.WithdrawCryptoProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * {@link WithdrawAccountProtectionPort}의 구현이다. AES-GCM으로 암호화하고 계좌번호 길이에 따라 마스킹한다.
 */
@Component
@RequiredArgsConstructor
public class WithdrawAccountProtectionAdapter implements WithdrawAccountProtectionPort {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;

    private final WithdrawCryptoProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public ProtectedBankAccount protect(BankAccount bankAccount) {
        return new ProtectedBankAccount(bankAccount.bankCode(),
                                        encrypt(bankAccount.number()),
                                        encrypt(bankAccount.holder()),
                                        bankAccount.maskNumber());
    }

    @Override
    public BankAccount reveal(ProtectedBankAccount protectedAccount) {
        return new BankAccount(protectedAccount.bankCode(),
                               decrypt(protectedAccount.encryptedBankAccount()),
                               decrypt(protectedAccount.encryptedAccountHolder()));
    }

    private String encrypt(String plainText) {
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, buildKey(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            return Base64.getEncoder().encodeToString(iv) + ":" + Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception exception) {
            throw new IllegalStateException("출금 계좌 정보를 암호화하지 못했습니다.", exception);
        }
    }

    private String decrypt(String cipherText) {
        try {
            String[] parts = cipherText.split(":", 2);
            byte[] iv = Base64.getDecoder().decode(parts[0]);
            byte[] encrypted = Base64.getDecoder().decode(parts[1]);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, buildKey(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("출금 계좌 정보를 복호화하지 못했습니다.", exception);
        }
    }

    private SecretKeySpec buildKey() throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] keyBytes = digest.digest(properties.secretKey().getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }
}
