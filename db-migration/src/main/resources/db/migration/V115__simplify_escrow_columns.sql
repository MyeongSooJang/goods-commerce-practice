-- 에스크로는 주문 항목 하나의 판매자 몫이다.
-- - reference_id/reference_type은 주문 항목만 가리키므로 order_item_id 하나로 줄이고 주문 항목당 하나만 둔다.
-- - 구매자는 order_payment.buyer_member_id가 안다.
-- - 환불은 남은 금액 전체만 하므로 누적 환불액(refunded_amount)은 원금과 남은 금액으로 알 수 있다.
-- - 이력에는 마지막 변경 시각이 아니라 보관·환불·정산 시각(created_at, refunded_at, released_at)을 쓴다.
-- 컬럼을 지우면 되돌릴 수 없으므로, 옮길 수 없는 데이터가 있으면 먼저 중단한다.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM payment.escrow WHERE reference_type <> 'ORDER_ITEM') THEN
        RAISE EXCEPTION 'payment.escrow에 reference_type이 ORDER_ITEM이 아닌 행이 있어 order_item_id로 옮길 수 없습니다. 정리한 뒤 다시 실행하세요.';
    END IF;
    IF EXISTS (SELECT 1 FROM payment.escrow GROUP BY reference_id HAVING COUNT(*) > 1) THEN
        RAISE EXCEPTION 'payment.escrow에 같은 주문 항목의 에스크로가 둘 이상 있어 order_item_id를 유일하게 만들 수 없습니다.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM payment.escrow e
        LEFT JOIN payment.order_payment p ON p.order_id = e.order_id
        WHERE p.order_id IS NULL OR p.buyer_member_id <> e.buyer_member_id
    ) THEN
        RAISE EXCEPTION 'payment.escrow의 구매자를 order_payment에서 찾을 수 없거나 서로 달라 buyer_member_id를 지울 수 없습니다.';
    END IF;
END $$;

ALTER TABLE payment.escrow
    DROP COLUMN reference_type,
    DROP COLUMN buyer_member_id,
    DROP COLUMN refunded_amount,
    DROP COLUMN updated_at;

ALTER TABLE payment.escrow
    RENAME COLUMN reference_id TO order_item_id;

ALTER TABLE payment.escrow
    ADD CONSTRAINT uq_escrow_order_item_id UNIQUE (order_item_id);
