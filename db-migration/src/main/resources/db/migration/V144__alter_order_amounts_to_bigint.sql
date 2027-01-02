DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM order_service.orders WHERE total_price <> trunc(total_price)) THEN
        RAISE EXCEPTION 'order_service.orders.total_price에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (SELECT 1 FROM order_service.order_items WHERE unit_price_snapshot <> trunc(unit_price_snapshot)) THEN
        RAISE EXCEPTION 'order_service.order_items.unit_price_snapshot에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE order_service.orders
    ALTER COLUMN total_price TYPE BIGINT
    USING total_price::BIGINT;

ALTER TABLE order_service.order_items
    ALTER COLUMN unit_price_snapshot TYPE BIGINT
    USING unit_price_snapshot::BIGINT;
