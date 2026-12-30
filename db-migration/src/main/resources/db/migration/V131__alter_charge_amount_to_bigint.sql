-- 충전 금액은 원 단위 정수(long)로 다룬다. 소수가 섞여 있으면 BIGINT로 바꿀 수 없으므로 먼저 확인한다.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.charge
        WHERE requested_amount <> trunc(requested_amount)
           OR approved_amount <> trunc(approved_amount)
    ) THEN
        RAISE EXCEPTION 'payment.charge에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.charge
    ALTER COLUMN requested_amount TYPE BIGINT
    USING requested_amount::BIGINT,
    ALTER COLUMN approved_amount TYPE BIGINT
    USING approved_amount::BIGINT;
