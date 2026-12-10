#!/bin/bash
# 로컬 입찰 부하 측정: 초기화 → 고정 도착률 부하 → 완전 처리까지 대기 → 불변식 검증.
# 사용: measure.sh <label>
# 환경변수: RATE=200 DURATION=60s BASE_URL=http://localhost:8090 OUT_DIR=./k6-results
# 전제: docker 의 postgres/kafka 컨테이너와 auction, payment 서비스가 떠 있어야 한다.
set -euo pipefail

LABEL="${1:?label 필요}"
RATE="${RATE:-200}"
DURATION="${DURATION:-60s}"
BASE_URL="${BASE_URL:-http://localhost:8090}"
OUT_DIR="${OUT_DIR:-./k6-results}"
mkdir -p "$OUT_DIR"

K6_DIR="$(cd "$(dirname "$0")/.." && pwd)"
AUCTION=aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaa201
PSQL="docker exec -i postgres psql -q -v ON_ERROR_STOP=1 -U postgres -d goods_mall"

consumer_lag() {
  docker exec kafka kafka-consumer-groups --bootstrap-server localhost:9092 --describe --group "$1" 2>/dev/null \
    | awk '$6 ~ /^[0-9]+$/ {sum += $6} END {print sum + 0}'
}

pending_bids() {
  $PSQL -tA -c "select count(*) from auction.bid where auction_id='$AUCTION' and status='PENDING'"
}

fully_processed() {
  [ "$(pending_bids)" = 0 ] && [ "$(consumer_lag payment-service)" = 0 ] && [ "$(consumer_lag auction-service)" = 0 ]
}

echo "[1/5] 이전 실행의 잔여 처리 대기"
until [ "$(consumer_lag payment-service)" = 0 ] && [ "$(consumer_lag auction-service)" = 0 ]; do sleep 2; done

echo "[2/5] 테스트 데이터 초기화"
$PSQL < "$K6_DIR/seed/reset_test_auctions.sql" > /dev/null

echo "[3/5] 부하 실행 RATE=$RATE/s DURATION=$DURATION"
K6_SUMMARY=$(k6 run --quiet -e RATE="$RATE" -e DURATION="$DURATION" -e BASE_URL="$BASE_URL" \
  "$K6_DIR/scenarios/concurrent-bid-rate.js" 2>&1 | grep K6_SUMMARY)
LOAD_ENDED_AT=$(date +%s)

echo "[4/5] 완전 처리(PENDING 0, lag 0)까지 대기"
until fully_processed; do sleep 1; done
DRAIN_SECONDS=$(( $(date +%s) - LOAD_ENDED_AT ))

echo "[5/5] 불변식 검증"
INVARIANTS=$($PSQL -tA -F: < "$K6_DIR/verify/invariants.sql" | tr '\n' ' ')
FINAL_STATUS=$($PSQL -tA -F= -c "select status, count(*) from auction.bid where auction_id='$AUCTION' group by status order by 1" | tr '\n' ' ')

echo "$LABEL | $K6_SUMMARY | drain_seconds=$DRAIN_SECONDS | 최종상태: $FINAL_STATUS | 불변식(위반수): $INVARIANTS" \
  | tee "$OUT_DIR/$LABEL.txt"
