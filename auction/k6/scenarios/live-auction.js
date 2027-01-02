/**
 * 실시간 경매 시나리오: 입찰자들이 WebSocket으로 최고가를 보면서 계속 경쟁 입찰하고, 마감까지 지켜본다.
 * 입찰자는 결과(확정·실패)를 받은 뒤 다음 입찰을 한다. 10%는 곧바로 한 번 더 누른다.
 * 첫 입찰의 결과가 이미 나왔으면 두 번째도 접수될 수 있으므로, 중복 접수 여부는 live-auction.sh가 DB에서 잰다.
 * 실행: auction/k6/local/live-auction.sh (데이터 초기화와 검증 포함)
 */
import http from 'k6/http';
import { Counter, Trend } from 'k6/metrics';
import { WebSocket } from 'k6/websockets';
import { BASE_URL, WS_URL } from '../config/thresholds.js';
import { CONCURRENT_BID_AUCTION_ID as AUCTION_ID, BASELINE_BIDDER_IDS } from '../helpers/data.js';
import { buyerHeaders } from '../helpers/auth.js';
import { recordBidResult } from '../helpers/metrics.js';

const BIDDERS = 30;
const START_PRICE = 50000;
const BID_UNIT = 1000;
const WARMUP_MS = 5000;
const BIDDING_MS = parseInt(__ENV.BIDDING_SECONDS || '120') * 1000;
const WATCH_MS = parseInt(__ENV.WATCH_SECONDS || '60') * 1000;
const THINK_MIN_MS = parseInt(__ENV.THINK_MIN_MS || '50');
const THINK_MAX_MS = parseInt(__ENV.THINK_MAX_MS || '300');
const RESULT_TIMEOUT_MS = 10000;

const acceptDuration = new Trend('bid_accept_ms', true);
const confirmDelay = new Trend('bid_confirm_delay_ms', true);
const failDelay = new Trend('bid_fail_delay_ms', true);
const broadcasts = new Counter('broadcast_received');
const confirmed = new Counter('bid_confirmed_seen');
const failedLower = new Counter('bid_failed_higher_exists');
const failedBalance = new Counter('bid_failed_balance');
const failedOther = new Counter('bid_failed_other');
const resultMissing = new Counter('bid_result_missing');
const duplicateAccepted = new Counter('duplicate_bid_accepted');
const rejectedOutdated = new Counter('bid_rejected_outdated_price');
const duplicateOutdated = new Counter('duplicate_bid_outdated_price');
const duplicateRejected = new Counter('duplicate_bid_rejected');
const priceDropped = new Counter('broadcast_price_dropped');
const socketErrors = new Counter('ws_errors');

export const options = {
  scenarios: {
    live_auction: {
      executor: 'per-vu-iterations',
      vus: BIDDERS,
      iterations: 1,
      maxDuration: `${(WARMUP_MS + BIDDING_MS + WATCH_MS) / 1000 + 30}s`,
    },
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    bid_server_error: ['count==0'],
    broadcast_price_dropped: ['count==0'],
    bid_result_missing: ['count==0'],
    bid_confirmed_seen: ['count>0'],
  },
};

export default function () {
  const bidderId = BASELINE_BIDDER_IDS[__VU - 1];
  const openedAt = Date.now();
  const screen = { price: null, leaderId: null };
  let waiting = null;

  const socket = new WebSocket(WS_URL);
  const isBiddingTime = () => Date.now() - openedAt < WARMUP_MS + BIDDING_MS;
  const scheduleNext = () => setTimeout(bid, THINK_MIN_MS + Math.random() * (THINK_MAX_MS - THINK_MIN_MS));

  function postBid(price) {
    return http.post(`${BASE_URL}/api/auctions/${AUCTION_ID}/bids`, JSON.stringify({ bidPrice: price }), {
      headers: buyerHeaders(bidderId),
      responseCallback: http.expectedStatuses(201, 400, 409),
    });
  }

  function bid() {
    if (!isBiddingTime()) {
      return;
    }
    if (screen.leaderId === bidderId) {
      scheduleNext();
      return;
    }
    const lowest = screen.price === null ? START_PRICE : screen.price + BID_UNIT;
    const price = lowest + BID_UNIT * Math.floor(Math.random() * 10);
    const sentAt = Date.now();
    const res = postBid(price);
    acceptDuration.add(res.timings.duration);
    recordBidResult(res);
    if (res.status !== 201) {
      if ((res.body || '').includes('BID_INCREMENT_NOT_MET')) {
        rejectedOutdated.add(1);
      }
      scheduleNext();
      return;
    }
    waiting = { prices: [price], remaining: 1, sentAt, timer: setTimeout(missResult, RESULT_TIMEOUT_MS) };
    if (Math.random() < 0.1) {
      pressAgain(price + BID_UNIT);
    }
  }

  function pressAgain(price) {
    const res = postBid(price);
    const code = res.body || '';
    if (res.status === 201) {
      duplicateAccepted.add(1);
      waiting.prices.push(price);
      waiting.remaining += 1;
    } else if (code.includes('PENDING_BID_EXISTS') || code.includes('HIGHEST_BIDDER_CANNOT_REBID')) {
      duplicateRejected.add(1);
    } else {
      duplicateOutdated.add(1);
    }
  }

  function missResult() {
    resultMissing.add(1);
    waiting = null;
    scheduleNext();
  }

  function settle(delayMetric) {
    delayMetric.add(Date.now() - waiting.sentAt);
    waiting.remaining -= 1;
    if (waiting.remaining > 0) {
      return;
    }
    clearTimeout(waiting.timer);
    waiting = null;
    scheduleNext();
  }

  function onPriceUpdated(event) {
    broadcasts.add(1);
    if (screen.price !== null && event.bidPrice <= screen.price) {
      priceDropped.add(1);
    }
    screen.price = event.bidPrice;
    screen.leaderId = event.bidderId;
    if (waiting && event.bidderId === bidderId && waiting.prices.includes(event.bidPrice)) {
      confirmed.add(1);
      settle(confirmDelay);
    }
  }

  function onBidFailed(message) {
    if (message.includes('더 높은')) {
      failedLower.add(1);
    } else if (message.includes('잔액')) {
      failedBalance.add(1);
    } else {
      failedOther.add(1);
    }
    if (waiting) {
      settle(failDelay);
    }
  }

  socket.onopen = () => socket.send('CONNECT\naccept-version:1.2\nheart-beat:0,0\n\n\x00');
  socket.onerror = (e) => {
    socketErrors.add(1);
    console.error(`WebSocket 오류: ${e.error}`);
  };
  socket.onmessage = (e) => {
    const frame = String(e.data);
    if (frame.startsWith('CONNECTED')) {
      socket.send(`SUBSCRIBE\nid:price\ndestination:/topic/auctions/${AUCTION_ID}\n\n\x00`);
      socket.send(`SUBSCRIBE\nid:me\ndestination:/topic/users/${bidderId}\n\n\x00`);
      setTimeout(scheduleNext, Math.max(0, WARMUP_MS - (Date.now() - openedAt)));
      return;
    }
    if (!frame.startsWith('MESSAGE')) {
      return;
    }
    const body = frame.substring(frame.indexOf('\n\n') + 2).replace(/\x00\s*$/, '');
    if (frame.includes('subscription:price')) {
      onPriceUpdated(JSON.parse(body));
    } else {
      onBidFailed(body);
    }
  };
  setTimeout(() => socket.close(), WARMUP_MS + BIDDING_MS + WATCH_MS);
}

export function handleSummary(data) {
  const count = (name) => data.metrics[name]?.values?.count ?? 0;
  const trend = (name) => {
    const v = data.metrics[name]?.values;
    return v ? `중앙값 ${v.med.toFixed(0)} / p95 ${v['p(95)'].toFixed(0)} / p99 ${v['p(99)'].toFixed(0)} / 최대 ${v.max.toFixed(0)}ms` : '-';
  };
  const lines = [
    `접수=${count('bid_success')} 거절(4xx)=${count('bid_rejected')}(가격이 이미 오름=${count('bid_rejected_outdated_price')}) 서버오류(5xx)=${count('bid_server_error')}`,
    `확정=${count('bid_confirmed_seen')} 실패[더높은입찰=${count('bid_failed_higher_exists')} 잔액=${count('bid_failed_balance')} 기타=${count('bid_failed_other')}] 결과없음=${count('bid_result_missing')}`,
    `연달아 누른 입찰: 첫 결과가 나온 뒤라 접수=${count('duplicate_bid_accepted')} 확인 중이라 거절=${count('duplicate_bid_rejected')} 가격이 낮아 거절=${count('duplicate_bid_outdated_price')}`,
    `화면 수신=${count('broadcast_received')} 가격역행=${count('broadcast_price_dropped')} WebSocket오류=${count('ws_errors')}`,
    `접수 응답: ${trend('bid_accept_ms')}`,
    `입찰→확정 표시: ${trend('bid_confirm_delay_ms')}`,
    `입찰→실패 안내: ${trend('bid_fail_delay_ms')}`,
  ];
  return { stdout: `${lines.map((l) => `K6 ${l}`).join('\n')}\n` };
}
