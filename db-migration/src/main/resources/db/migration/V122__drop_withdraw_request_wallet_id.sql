-- 회원과 지갑은 1:1(uq_wallet_member_id)이라 출금 요청의 지갑 ID는 member_id와 중복이다.
-- 컬럼에 걸린 인덱스는 함께 삭제된다.
ALTER TABLE payment.withdraw_request
    DROP COLUMN IF EXISTS wallet_id;
