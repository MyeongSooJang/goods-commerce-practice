DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM payment.wallet WHERE balance <> trunc(balance)) THEN
        RAISE EXCEPTION 'payment.wallet.balance에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.wallet
    ALTER COLUMN balance TYPE BIGINT
    USING balance::BIGINT;
