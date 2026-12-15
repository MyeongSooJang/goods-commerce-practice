DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.order_payment
        WHERE total_amount <> trunc(total_amount)
    ) THEN
        RAISE EXCEPTION 'payment.order_payment에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM payment.order_payment_allocation
        WHERE amount <> trunc(amount)
    ) THEN
        RAISE EXCEPTION 'payment.order_payment_allocation에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.order_payment
    ALTER COLUMN total_amount TYPE BIGINT USING total_amount::BIGINT;

ALTER TABLE payment.order_payment_allocation
    ALTER COLUMN amount TYPE BIGINT USING amount::BIGINT;
