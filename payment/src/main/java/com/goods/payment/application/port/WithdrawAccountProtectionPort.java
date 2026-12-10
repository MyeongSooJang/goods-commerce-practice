package com.goods.payment.application.port;

/**
 * 출금 계좌 정보를 저장하기 전에 암호화하고, 보여 줄 마스킹 값을 만든다.
 */
public interface WithdrawAccountProtectionPort {

    /** 평문을 저장용 암호문으로 바꾼다. */
    String encrypt(String plainText);

    /** 정규화된 계좌번호를 마스킹한 값으로 바꾼다. */
    String mask(String normalizedBankAccount);
}
