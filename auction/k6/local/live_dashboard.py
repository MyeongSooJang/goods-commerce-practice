"""입찰 부하테스트 실시간 진행 화면. DB·Kafka를 읽기만 한다 (쓰기 없음).
실행: python live_dashboard.py  →  http://localhost:8765
"""
import json, subprocess, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

AUCTION_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaa201"
SQL = f"""
select json_build_object(
 'bid',     (select coalesce(json_object_agg(status,c),'{{}}'::json) from (select status,count(*) c from auction.bid where auction_id='{AUCTION_ID}' group by status) t),
 'outbox',  (select coalesce(json_object_agg(status,c),'{{}}'::json) from (select status,count(*) c from auction.outbox_event group by status) t),
 'deposit', (select coalesce(json_object_agg(status,c),'{{}}'::json) from (select status,count(*) c from payment.auction_deposit where auction_id='{AUCTION_ID}' group by status) t),
 'price',   (select current_highest_price from auction.auction where auction_id='{AUCTION_ID}'),
 'start',   (select start_price from auction.auction where auction_id='{AUCTION_ID}')
)"""

lag = {"auction-service": None, "payment-service": None}


def run(cmd, timeout=8):
    return subprocess.run(cmd, capture_output=True, text=True, timeout=timeout, encoding="utf-8", errors="replace").stdout


def poll_lag():
    while True:
        for g in lag:
            try:
                out = run(["docker", "exec", "kafka", "kafka-consumer-groups", "--bootstrap-server",
                           "localhost:9092", "--describe", "--group", g])
                total = 0
                for line in out.splitlines():
                    p = line.split()
                    # GROUP TOPIC PARTITION CURRENT-OFFSET LOG-END-OFFSET LAG ...
                    if len(p) >= 6 and p[0] == g and p[5].isdigit():
                        total += int(p[5])
                lag[g] = total
            except Exception:
                lag[g] = None
        time.sleep(2)


def snapshot():
    try:
        out = run(["docker", "exec", "postgres", "psql", "-U", "postgres", "-d", "goods_mall", "-tA", "-c", SQL])
        d = json.loads(out.strip())
    except Exception as e:
        d = {"error": str(e)}
    d["lag"] = dict(lag)
    d["t"] = time.time()
    return d


HTML = """<!doctype html><meta charset="utf-8"><title>입찰 부하테스트 실시간</title>
<style>
body{font-family:'Segoe UI',sans-serif;background:#0f172a;color:#e2e8f0;margin:0;padding:20px}
h1{font-size:1.3rem;margin:0 0 4px}.sub{color:#94a3b8;font-size:.85rem;margin-bottom:16px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:12px;margin-bottom:16px}
.card{background:#1e293b;border-radius:10px;padding:14px 16px}.l{font-size:.72rem;color:#94a3b8;text-transform:uppercase}
.v{font-size:1.9rem;font-weight:700}.h{font-size:.72rem;color:#64748b}
canvas{background:#1e293b;border-radius:10px;width:100%;height:260px}
.legend span{margin-right:14px;font-size:.8rem}.dot{display:inline-block;width:10px;height:10px;border-radius:50%;margin-right:4px}
</style>
<h1>경매 입찰 부하테스트 — 비즈니스 진행</h1>
<div class="sub">단일 경매(aaaaaaaa…201) · 1초마다 갱신 · <span id="clock"></span></div>
<div class="grid" id="cards"></div>
<div class="legend" id="legend"></div>
<canvas id="c" width="1200" height="260"></canvas>
<script>
const COL={PENDING:'#f59e0b',ACTIVE:'#3b82f6',OUTBID:'#a855f7',CANCELED:'#9ca3af',PAYMENT_COMPLETED:'#22c55e'};
const LBL={PENDING:'접수(PENDING)',ACTIVE:'낙찰 진행(ACTIVE)',OUTBID:'역전됨(OUTBID)',CANCELED:'취소(CANCELED)',PAYMENT_COMPLETED:'결제완료'};
const hist=[];let prevTotal=null,prevT=null;
function card(l,v,h,c){return `<div class="card"><div class="l">${l}</div><div class="v" style="color:${c||'#e2e8f0'}">${v}</div><div class="h">${h||''}</div></div>`}
function sum(o){return Object.values(o||{}).reduce((a,b)=>a+b,0)}
async function tick(){
  let d;try{d=await (await fetch('/data')).json()}catch(e){return}
  if(d.error){document.getElementById('cards').innerHTML=card('오류',d.error.slice(0,40));return}
  const total=sum(d.bid);let rate='-';
  if(prevTotal!==null&&d.t>prevT){rate=((total-prevTotal)/(d.t-prevT)).toFixed(1)+'/s'}
  prevTotal=total;prevT=d.t;
  const b=d.bid||{},ob=d.outbox||{},dp=d.deposit||{},lg=d.lag||{};
  document.getElementById('cards').innerHTML=
    card('접수된 입찰(누적)',total.toLocaleString(),'초당 증가 '+rate,'#60a5fa')+
    card('현재 최고가',d.price?Number(d.price).toLocaleString():'-','시작가 '+(d.start?Number(d.start).toLocaleString():'-'),'#34d399')+
    card('미처리(PENDING)',(b.PENDING||0).toLocaleString(),'보증금 처리 대기','#fbbf24')+
    card('Outbox 대기',(ob.PENDING||0).toLocaleString(),'발행됨 '+(ob.PUBLISHED||0).toLocaleString(),(ob.PENDING||0)>0?'#f87171':'#e2e8f0')+
    card('보증금 HELD',(dp.HELD||0).toLocaleString(),'환불 '+(dp.REFUNDED||0).toLocaleString())+
    card('Kafka lag(auction)',lg['auction-service']??'-','payment 결과 소비')+
    card('Kafka lag(payment)',lg['payment-service']??'-','수수료 차감 요청 소비');
  hist.push({t:d.t,b});if(hist.length>180)hist.shift();draw();
  document.getElementById('clock').textContent=new Date().toLocaleTimeString();
}
function draw(){
  const cv=document.getElementById('c'),x=cv.getContext('2d'),W=cv.width,H=cv.height,P=40;
  x.clearRect(0,0,W,H);const keys=Object.keys(COL);
  let max=1;hist.forEach(h=>keys.forEach(k=>max=Math.max(max,h.b[k]||0)));
  x.strokeStyle='#334155';x.fillStyle='#64748b';x.font='11px sans-serif';
  for(let i=0;i<=4;i++){const y=H-P-(H-P-10)*i/4;x.beginPath();x.moveTo(P,y);x.lineTo(W-10,y);x.stroke();x.fillText(Math.round(max*i/4),4,y+4)}
  keys.forEach(k=>{x.strokeStyle=COL[k];x.lineWidth=2;x.beginPath();
    hist.forEach((h,i)=>{const px=P+(W-P-10)*i/Math.max(hist.length-1,1),py=H-P-(H-P-10)*((h.b[k]||0)/max);i?x.lineTo(px,py):x.moveTo(px,py)});x.stroke()});
  document.getElementById('legend').innerHTML=keys.map(k=>`<span><span class="dot" style="background:${COL[k]}"></span>${LBL[k]}</span>`).join('');
}
setInterval(tick,1000);tick();
</script>"""


class H(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/data":
            body, ctype = json.dumps(snapshot()).encode(), "application/json"
        else:
            body, ctype = HTML.encode("utf-8"), "text/html; charset=utf-8"
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    threading.Thread(target=poll_lag, daemon=True).start()
    print("live dashboard: http://localhost:8765", flush=True)
    ThreadingHTTPServer(("127.0.0.1", 8765), H).serve_forever()
