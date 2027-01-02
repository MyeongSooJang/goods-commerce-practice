DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM product.product WHERE price <> trunc(price)) THEN
        RAISE EXCEPTION 'product.product.price에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE product.product
    ALTER COLUMN price TYPE BIGINT
    USING price::BIGINT;
