DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM auction.auction WHERE start_price <> trunc(start_price) OR bid_unit <> trunc(bid_unit) OR current_highest_price <> trunc(current_highest_price)) THEN
        RAISE EXCEPTION 'auction.auction 금액에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (SELECT 1 FROM auction.bid WHERE bid_price <> trunc(bid_price)) THEN
        RAISE EXCEPTION 'auction.bid 금액에 원 단위가 아닌 값이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE auction.auction
    ALTER COLUMN start_price TYPE BIGINT
    USING start_price::BIGINT,
    ALTER COLUMN bid_unit TYPE BIGINT
    USING bid_unit::BIGINT,
    ALTER COLUMN current_highest_price TYPE BIGINT
    USING current_highest_price::BIGINT;

ALTER TABLE auction.bid
    ALTER COLUMN bid_price TYPE BIGINT
    USING bid_price::BIGINT;
