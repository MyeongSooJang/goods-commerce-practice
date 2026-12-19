DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM settlement.settlement
        WHERE total_sales_amount <> trunc(total_sales_amount)
           OR fee_amount <> trunc(fee_amount)
           OR final_settlement_amount <> trunc(final_settlement_amount)
           OR settled_amount <> trunc(settled_amount)
    ) THEN
        RAISE EXCEPTION 'settlement.settlement에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM settlement.settlement_item
        WHERE gross_amount <> trunc(gross_amount)
           OR fee_amount <> trunc(fee_amount)
           OR net_amount <> trunc(net_amount)
    ) THEN
        RAISE EXCEPTION 'settlement.settlement_item에 원 단위가 아닌 금액이 있어 BIGINT로 바꿀 수 없습니다.';
    END IF;
END $$;

ALTER TABLE settlement.settlement
    ALTER COLUMN total_sales_amount TYPE BIGINT USING total_sales_amount::BIGINT,
    ALTER COLUMN fee_amount TYPE BIGINT USING fee_amount::BIGINT,
    ALTER COLUMN final_settlement_amount TYPE BIGINT USING final_settlement_amount::BIGINT,
    ALTER COLUMN settled_amount TYPE BIGINT USING settled_amount::BIGINT;

ALTER TABLE settlement.settlement_item
    ALTER COLUMN gross_amount TYPE BIGINT USING gross_amount::BIGINT,
    ALTER COLUMN fee_amount TYPE BIGINT USING fee_amount::BIGINT,
    ALTER COLUMN net_amount TYPE BIGINT USING net_amount::BIGINT;
