-- 출금 요청은 만들어질 때 바로 PROCESSING이 되고, 출금 요청과 지갑 원장의 연결은
-- wallet_transaction.reference_id(reference_type = 'WITHDRAW_REQUEST')가 갖는다.
-- REQUESTED 상태와 출금 요청 쪽의 원장 ID는 더 이상 쓰지 않는다.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM payment.withdraw_request WHERE status = 'REQUESTED') THEN
        RAISE EXCEPTION 'payment.withdraw_request에 REQUESTED 상태 행이 있어 진행할 수 없습니다. PROCESSING 또는 FAILED로 정리한 뒤 다시 실행하세요.';
    END IF;
END $$;

ALTER TABLE payment.withdraw_request
    DROP COLUMN IF EXISTS wallet_transaction_id;
