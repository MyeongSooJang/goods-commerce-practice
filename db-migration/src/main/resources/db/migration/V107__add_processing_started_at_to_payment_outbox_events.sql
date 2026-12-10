-- PROCESSING 으로 선점된 시각. 복구 작업이 생성 시각(created_at)이 아니라 이 시각으로 "멈춘 이벤트"를 판단하도록 추가한다.
-- (생성 시각 기준이면 5분 넘게 쌓인 백로그를 선점해 전송하는 중인 이벤트까지 PENDING 으로 되돌려 중복 전송한다.)
ALTER TABLE payment.outbox_events ADD COLUMN processing_started_at TIMESTAMP;
