-- 부분 환불된 에스크로의 refunded_at이 비어 있어 이력에서 환불 시각을 알 수 없었다.
-- 이제 환불할 때마다 마지막 환불 시각을 남기므로, 기존 행은 성공한 환불 항목의 마지막 시각으로 채운다.
UPDATE payment.escrow e
SET refunded_at = r.last_refunded_at
FROM (
    SELECT order_item_id, MAX(updated_at) AS last_refunded_at
    FROM payment.payment_refund_item
    WHERE status = 'SUCCEEDED'
    GROUP BY order_item_id
) r
WHERE e.reference_id = r.order_item_id
  AND e.reference_type = 'ORDER_ITEM'
  AND e.refunded_at IS NULL
  AND e.amount < e.original_amount;
