package com.goods.member.application.port;

/**
 * 판매자 계좌번호를 임시 저장 전에 암호화하고, 판매자 등록 때 복호화한다.
 */
public interface AccountEncryptionPort {

    String encrypt(String plainText);

    String decrypt(String encryptedValue);
}
