package com.goods.payment.application.port;

/**
 * 출금 계좌 정보를 저장하기 전에 암호화한다.
 */
public interface WithdrawAccountProtectionPort {

    /** 평문을 저장용 암호문으로 바꾼다. */
    String encrypt(String plainText);
}
