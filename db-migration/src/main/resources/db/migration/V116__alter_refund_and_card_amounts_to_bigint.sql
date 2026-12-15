-- 환불·카드 금액은 원 단위 정수(long)로 다룬다. 소수가 섞여 있으면 BIGINT로 바꿀 수 없으므로 먼저 확인한다.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payment.payment_refund
        WHERE total_refund_amount <> trunc(total_refund_amount)
    ) THEN
        RAISE EXCEPTION 'payment.payment_refund에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM payment.payment_refund_item
        WHERE refund_amount <> trunc(refund_amount)
    ) THEN
        RAISE EXCEPTION 'payment.payment_refund_item에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM payment.payment_refund_allocation
        WHERE amount <> trunc(amount)
    ) THEN
        RAISE EXCEPTION 'payment.payment_refund_allocation에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM payment.card_transaction
        WHERE requested_amount <> trunc(requested_amount)
           OR approved_amount <> trunc(approved_amount)
           OR remaining_amount <> trunc(remaining_amount)
    ) THEN
        RAISE EXCEPTION 'payment.card_transaction에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.payment_refund
    ALTER COLUMN total_refund_amount TYPE BIGINT
    USING total_refund_amount::BIGINT;

ALTER TABLE payment.payment_refund_item
    ALTER COLUMN refund_amount TYPE BIGINT
    USING refund_amount::BIGINT;

ALTER TABLE payment.payment_refund_allocation
    ALTER COLUMN amount TYPE BIGINT
    USING amount::BIGINT;

ALTER TABLE payment.card_transaction
    ALTER COLUMN requested_amount TYPE BIGINT
    USING requested_amount::BIGINT,
    ALTER COLUMN approved_amount TYPE BIGINT
    USING approved_amount::BIGINT,
    ALTER COLUMN remaining_amount TYPE BIGINT
    USING remaining_amount::BIGINT;
