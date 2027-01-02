#!/bin/bash
# 30명 실시간 경매 테스트: 초기화 → 입찰 → 마감 대기 → 불변식 검증.
# 사용: live-auction.sh [입찰 시간(초), 기본 120]
# 환경변수: THINK_MIN_MS, THINK_MAX_MS = 결과를 받은 뒤 다음 입찰까지의 간격(기본 50~300ms)
# 전제: docker 의 postgres/kafka 컨테이너와 auction, payment 서비스가 떠 있어야 한다.
set -euo pipefail

BIDDING_SECONDS="${1:-120}"
BASE_URL="${BASE_URL:-http://localhost:8090}"
K6_DIR="$(cd "$(dirname "$0")/.." && pwd)"
AUCTION=aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaa201
PSQL="docker exec -i postgres psql -q -v ON_ERROR_STOP=1 -U postgres -d goods_mall"
SAMPLES="$(mktemp)"

echo "[1/4] 테스트 데이터 초기화"
for file in seed_baseline_wallets load_test_auctions reset_test_auctions; do
  $PSQL < "$K6_DIR/seed/$file.sql" > /dev/null
done
$PSQL -c "update auction.auction
             set status = 'ONGOING', started_at = now() at time zone 'Asia/Seoul',
                 scheduled_close_at = now() at time zone 'Asia/Seoul' + interval '$((BIDDING_SECONDS + 7)) seconds',
                 ended_at = now() at time zone 'Asia/Seoul' + interval '$((BIDDING_SECONDS + 7)) seconds'
           where auction_id = '$AUCTION'"

echo "[2/4] 30명이 ${BIDDING_SECONDS}초 동안 입찰"
$PSQL -tA > "$SAMPLES" <<SQL &
do \$\$
declare pending int; same_bidder int; peak int := 0; peak_same int := 0;
begin
  for i in 1..$(((BIDDING_SECONDS + 10) * 20)) loop
    select coalesce(sum(n), 0), coalesce(max(n), 0) into pending, same_bidder
      from (select count(*) n from auction.bid
             where auction_id = '$AUCTION' and status = 'PENDING' group by bidder_id) t;
    peak := greatest(peak, pending);
    peak_same := greatest(peak_same, same_bidder);
    perform pg_sleep(0.05);
  end loop;
  perform set_config('test.peak', '전체=' || peak || ' 한사람=' || peak_same, false);
end \$\$;
select current_setting('test.peak');
SQL
SAMPLER=$!
k6 run --quiet -e BASE_URL="$BASE_URL" -e BIDDING_SECONDS="$BIDDING_SECONDS" \
  -e THINK_MIN_MS="${THINK_MIN_MS:-50}" -e THINK_MAX_MS="${THINK_MAX_MS:-300}" "$K6_DIR/scenarios/live-auction.js" 2>&1 || echo "k6 기준 미달"
wait $SAMPLER
echo "동시에 확인 중인 입찰의 최댓값: $(tr -d '\r\n' < "$SAMPLES")"

echo "[3/4] 마감 결과"
for _ in $(seq 1 30); do
  [ "$($PSQL -tA -c "select status from auction.auction where auction_id='$AUCTION'")" != ONGOING ] && break
  sleep 2
done
$PSQL -tA -F' ' -c "select '경매상태=' || status, '최고가=' || current_highest_price, '연장=' || extract(epoch from ended_at - scheduled_close_at)::int || '초', '마감처리=' || to_char(updated_at, 'HH24:MI:SS'), '마감시각=' || to_char(ended_at, 'HH24:MI:SS') from auction.auction where auction_id='$AUCTION'"
$PSQL -tA -F= -c "select status, count(*) from auction.bid where auction_id='$AUCTION' group by 1 order by 1"

echo "[4/4] 불변식 위반 수 (모두 0이어야 정상)"
$PSQL -tA -F= < "$K6_DIR/verify/invariants.sql"
rm -f "$SAMPLES"
