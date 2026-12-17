-- 기존 출금 요청은 은행을 알 수 없어 NULL을 허용한다. 새 요청의 필수 여부는 도메인이 보장한다.
ALTER TABLE payment.withdraw_request
    ADD COLUMN IF NOT EXISTS bank_code VARCHAR(20);
