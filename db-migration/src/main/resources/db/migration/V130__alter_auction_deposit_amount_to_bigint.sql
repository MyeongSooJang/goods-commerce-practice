-- 경매 예치금은 원 단위 정수(long)로 다룬다. 소수가 섞여 있으면 BIGINT로 바꿀 수 없으므로 먼저 확인한다.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.auction_deposit
        WHERE deposit_amount <> trunc(deposit_amount)
    ) THEN
        RAISE EXCEPTION 'payment.auction_deposit에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.auction_deposit
    ALTER COLUMN deposit_amount TYPE BIGINT
    USING deposit_amount::BIGINT;
