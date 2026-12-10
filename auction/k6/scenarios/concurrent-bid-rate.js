/**
 * 고정 도착률 단일 경매 입찰 (개선 전후를 같은 부하로 비교하기 위한 시나리오)
 *
 * concurrent-bid.js 는 sleep 없는 폐쇄형 루프라 응답이 빠를수록 요청이 늘어 전후 부하가 달라진다.
 * 이 시나리오는 초당 도착 건수(RATE)를 고정한다. 입찰가 결정은 concurrent-bid.js 와 같다.
 *
 * 실행: k6 run -e RATE=200 -e DURATION=60s -e BASE_URL=http://localhost:8090 concurrent-bid-rate.js
 */
import http from 'k6/http';
import { BASE_URL } from '../config/thresholds.js';
import { CONCURRENT_BID_AUCTION_ID, BASELINE_BIDDER_IDS } from '../helpers/data.js';
import { buyerHeaders } from '../helpers/auth.js';
import { fetchAuctionState } from '../helpers/bid.js';
import { recordBidResult } from '../helpers/metrics.js';

const RATE = parseInt(__ENV.RATE || '200');
const DURATION = __ENV.DURATION || '60s';

export const options = {
  scenarios: {
    bid_rate: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: 100,
      maxVUs: 400,
    },
  },
};

export default function () {
  const bidderId = BASELINE_BIDDER_IDS[Math.floor(Math.random() * BASELINE_BIDDER_IDS.length)];
  const state = fetchAuctionState(CONCURRENT_BID_AUCTION_ID);
  if (state === null) {
    return;
  }
  const bidPrice = state.minBidPrice + state.bidUnit * Math.floor(Math.random() * 10);
  const res = http.post(
    `${BASE_URL}/api/auctions/${CONCURRENT_BID_AUCTION_ID}/bids`,
    JSON.stringify({ bidPrice }),
    { headers: buyerHeaders(bidderId), responseCallback: http.expectedStatuses(201, 400, 409, 422) }
  );
  recordBidResult(res);
}

export function handleSummary(data) {
  const count = (name) => data.metrics[name]?.values?.count || 0;
  const summary = {
    rate: RATE,
    duration: DURATION,
    accepted: count('bid_success'),
    rejected: count('bid_rejected'),
    serverErrors: count('bid_server_error'),
  };
  return { stdout: `K6_SUMMARY ${JSON.stringify(summary)}\n` };
}
