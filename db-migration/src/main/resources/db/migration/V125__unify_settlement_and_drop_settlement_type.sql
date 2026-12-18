DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM settlement.settlement WHERE settlement_status = 'PENDING') THEN
        RAISE EXCEPTION 'settlement.settlement에 PENDING 정산이 남아 있어 상태를 없앨 수 없습니다. 지급을 요청하거나 정리한 뒤 다시 실행하세요.';
    END IF;
    IF EXISTS (SELECT 1 FROM settlement.settlement_item WHERE settlement_item_status = 'PROCESSING') THEN
        RAISE EXCEPTION 'settlement.settlement_item에 PROCESSING 항목이 남아 있어 상태를 없앨 수 없습니다. 정리한 뒤 다시 실행하세요.';
    END IF;
END $$;

DROP INDEX IF EXISTS settlement.uq_monthly_settlement_seller_year_month;
DROP INDEX IF EXISTS settlement.idx_settlement_seller_year_month_type;

ALTER TABLE settlement.settlement
    DROP COLUMN settlement_type,
    ALTER COLUMN settlement_status DROP DEFAULT;
