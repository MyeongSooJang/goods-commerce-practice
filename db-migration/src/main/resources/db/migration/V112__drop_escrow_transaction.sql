-- 에스크로 이력(escrow_transaction)은 금액이 바뀌는 출처가 환불 하나뿐이라 에스크로와 환불 항목의 사본이었다.
-- 이력은 이제 escrow와 payment_refund_item에서 조회할 때마다 만들므로 테이블을 지운다.
DROP TABLE IF EXISTS payment.escrow_transaction;
