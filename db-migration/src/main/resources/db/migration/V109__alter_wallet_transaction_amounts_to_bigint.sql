DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.wallet_transaction
        WHERE amount <> trunc(amount) OR balance_after <> trunc(balance_after)
    ) THEN
        RAISE EXCEPTION 'payment.wallet_transaction에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.wallet_transaction
    ALTER COLUMN amount TYPE BIGINT
    USING amount::BIGINT,
    ALTER COLUMN balance_after TYPE BIGINT
    USING balance_after::BIGINT;
