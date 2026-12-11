DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.withdraw_request
        WHERE amount <> trunc(amount)
           OR fee <> trunc(fee)
           OR actual_amount <> trunc(actual_amount)
    ) THEN
        RAISE EXCEPTION 'payment.withdraw_request 금액에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.withdraw_request
    ALTER COLUMN amount TYPE BIGINT
    USING amount::BIGINT,
    ALTER COLUMN fee TYPE BIGINT
    USING fee::BIGINT,
    ALTER COLUMN actual_amount TYPE BIGINT
    USING actual_amount::BIGINT;
