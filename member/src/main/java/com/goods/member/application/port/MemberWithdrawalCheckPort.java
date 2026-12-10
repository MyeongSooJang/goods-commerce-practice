package com.goods.member.application.port;

import com.goods.member.domain.entity.Member;

/**
 * 다른 서비스(주문·상품·경매·결제·정산)에 남은 진행 건을 확인해 회원 탈퇴 가능 여부를 검사한다.
 */
public interface MemberWithdrawalCheckPort {

    /** 탈퇴할 수 없거나 확인할 수 없으면 {@code MemberWithdrawalException}을 던진다. */
    void validateWithdrawable(Member member, String authorizationHeader);
}
