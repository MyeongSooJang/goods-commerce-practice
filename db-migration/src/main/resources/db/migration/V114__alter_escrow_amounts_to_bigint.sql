-- 에스크로 금액은 원 단위 정수(Money)로 다룬다. 소수가 섞여 있으면 BIGINT로 바꿀 수 없으므로 먼저 확인한다.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.escrow
        WHERE amount <> trunc(amount)
           OR original_amount <> trunc(original_amount)
           OR refunded_amount <> trunc(refunded_amount)
    ) THEN
        RAISE EXCEPTION 'payment.escrow에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.escrow
    ALTER COLUMN amount TYPE BIGINT
    USING amount::BIGINT,
    ALTER COLUMN original_amount TYPE BIGINT
    USING original_amount::BIGINT,
    ALTER COLUMN refunded_amount TYPE BIGINT
    USING refunded_amount::BIGINT;
