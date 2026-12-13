# payment 행동 지도와 전체 작업 목록

- 작성 방식: 진입점에서 출발한 분석과 도메인에서 출발한 분석을 따로 만들고, 서로 교차 검토한 뒤 합쳐, 별도 검증으로 코드와 대조했다(2026-12-13). 기준 커밋 `066d22ae`. 작업 진행은 루트 `PLAN.md`에서 체크한다.
- 경로는 `payment/src/main/java/com/goods/payment/` 아래를 줄여 쓴다. `svc/` = `application/service/`, `ent/` = `domain/entity/`, `kafka/` = `infrastructure/messaging/kafka/`.
- "(추정)"이 없는 주장은 코드·grep으로 확인했다. "쓰이지 않음"은 payment `main`·`test` grep 결과다. 실행·DB로 재현한 것은 없다.

---

## 0. 한눈에

- 진입점 28개: HTTP 20(`PaymentController` 17, 관리자 2, 내부 1), Kafka 5, 커밋 리스너·스케줄 3.
- 리팩터링 전에 돈이 어긋날 수 있는 문제가 먼저 있다(1장). 가장 급한 것은 **내부용 API가 열려 있어 직접 호출로 환불·부분 커밋을 일으킬 수 있는 것**, **환불 검증이 돈 이동 뒤에 있는 구조**, **구매확정 경로(자동은 안 풀리고, 수동은 반품 중 항목까지 풂)**, **지갑 잠금 누락**이다.
- 행동을 맡은 객체가 없어 Service가 대신 판단하는 곳이 도메인마다 있다. 새로 필요한 객체: 결제 항목 묶음, 판매자/주문 에스크로 묶음, PG 승인 값 객체, 카드 결제 묶음(남은 취소 가능 금액), 반품 배송비 정책, 정산 지급 Service.
- 돈이 움직이는 쓰기 진입점 7개(`/card/confirm`, `/cancellations`, `/seller/refunds/confirm`, `/charge/fail`, 구매확정·보증금 반환·정산 지급 consumer)에 테스트가 없다. 리팩터링 전에 특성 테스트가 필요하다.
- 검증: 이 문서는 별도 에이전트가 코드와 대조했다. 1장 P1~P20 중 틀린 항목은 없었고(부분 맞음 2개는 고쳐 반영), 새로 찾은 문제 7개를 N1~N7로 더했다. 실행·DB로 재현한 것은 없다.

---

## 1. 리팩터링보다 먼저 볼 버그 의심 (우선순위순)

### 1-1. 돈이 어긋나는 것

| 순위 | # | 문제 | 근거 | 확인 수준 |
|---|---|---|---|---|
| 1 | P6 | **내부 호출용 API 3개가 로그인 사용자에게 열려 있다.** `/orders`, `/cancellations`, `/auctions/bid-fees`가 body의 회원 ID를 인증 헤더와 대조하지 않는다. 구매자는 `/cancellations`를 직접 불러 order 모르게 자기 주문을 환불받을 수 있다. 지갑 결제는 order 검증 없이 지정한 buyerId 지갑을 차감한다. | gateway `application.yml:286-288`, `PaymentController.java:103-117,316-334,372-378`, `svc/OrderPaymentService.java:55-109` | 코드 확인, 네트워크 앞단 차단 여부 미확인 |
| 1 | N1 | **판매자 반품 API를 직접 다건으로 부르면 부분 커밋을 일부러 일으킬 수 있다.** 앞쪽 항목이 배송비 공제로 0원이 되게 보내면 P2가 일어나 에스크로는 줄지 않고 구매자 지갑에만 입금된다. 새 취소 요청 ID로 반복할 수 있다. order는 FAILED를 받으면 자기 트랜잭션을 롤백해(`ReturnInspectService.java:93-95`) payment의 부분 결과를 모른다. 정상 흐름(order는 항목 하나씩 요청, `ReturnInspectService.java:87-92`)에서는 생기지 않는다. | `PaymentController.java:336-344`(역할만 확인), `svc/PaymentRefundService.java:248-264` + P2 | 코드 경로 확인 |
| 2 | P2 | **환불 검증이 돈 이동 뒤에 있고, 실패해도 그때까지 한 일이 커밋된다.** `processCancellation`이 `catch (RuntimeException)`에서 FAILED를 저장하고 정상 반환한다. 엔티티·Service에서 난 예외는 rollback-only를 만들지 않으므로, 그 전에 한 지갑 입금·Toss 취소·취소 행·배분·차감된 에스크로가 함께 커밋된다. 돈 이동 앞으로 옮길 검사는 HELD 존재(`:464-468`), 항목별 에스크로 존재(`:475-479`), `Escrow.applyRefundAmount`의 상태·금액 검사다(`:495-497` 합계 대조는 항상 참이라 의미 없음). 제약 위반처럼 flush 때 나는 예외는 전체 롤백이라 부분 커밋이 아니다. | `svc/PaymentRefundService.java:130-166`(지갑 `:429-439`, PG `:647`, 취소 행 `:672`, 배분 `:133`, 에스크로 `:482`) | 코드 확인 |
| 3 | P1 | **7일 자동 구매확정이 payment에 이벤트를 보내지 않는다.** 자동 확정 주문의 에스크로는 HELD로 남아 정산 후보가 생기지 않고, 판매자 탈퇴 검사도 계속 막힌다. 자동 확정 알림 토픽 `payment.auto-purchase-confirmed`는 notification만 구독하고 발행자가 없다. 원인은 order다. | order `OrderAutoConfirmScheduler.java:24-36`(`order.complete()`만), `announcePurchaseConfirmed` 호출은 `OrderConfirmService.java:37,59,72`뿐, payload `"MANUAL"` 고정(`OrderCompletedEvent.java:23`) | 코드 확인 |
| 3 | N2 | **수동 구매확정이 반품 신청 중인 항목의 에스크로까지 푼다.** 주문은 `RETURN_REQUESTED` 항목이 있어도 확정되고, `OrderConfirmService`가 판매자별 이벤트를 무조건 보낸다. payment는 그 판매자의 HELD 에스크로를 모두 풀고, 이후 판매자 반품은 `isHeld` 검사에서 거절된다. 반품 중 상품 대금이 판매자에게 정산되고 구매자 환불은 막힌다. 원인은 order다. | order `Order.java:303-312`, `OrderConfirmService.java:36-37`; payment `EscrowReleaseService.java:57-78`, `PaymentRefundService.java:195-197` | 코드상 가능, 화면 흐름에서 이 상태 조합이 실제로 나오는지 확인 필요 |
| 4 | P4 | **지갑을 잠금 없이 바꾸는 곳 4곳.** payment 어디에도 `@Version`이 없다. 같은 구매자의 동시 결제로 잔액을 넘겨 쓸 수 있다. 출금·보증금은 `ForUpdate`를 쓴다. | `svc/ConfirmChargeService.java:84`, `svc/OrderPaymentService.java:66`, `svc/PaymentRefundService.java:429`, `kafka/SellerSettlementPayoutRequestedEventConsumer.java:96` | 지갑 변경 호출부 전수 확인 |
| 5 | P11 | **에스크로 풀기가 잠금 없이 읽는다.** 같은 주문의 환불은 `lockAllByOrderId`로 잠그므로 둘이 경쟁하면 한쪽 변경이 사라질 수 있다. | `svc/EscrowReleaseService.java:45-48` vs `svc/PaymentRefundService.java:100` | 코드 확인 |
| 5 | P12 | **판매자 반품 경로에서 주문 잠금이 사실상 효과가 없다.** 잠금 전에 에스크로를 읽어(`:172-175`) 영속성 컨텍스트에 올려 두므로, 잠금 쿼리(`:100`)는 행만 잠그고 엔티티를 새로 고치지 않는다. 요청 금액도 `applyRefundAmount`(`:482`)도 옛 `amount`에서 계산해 저장해, 그 사이 커밋된 다른 환불의 차감을 덮어쓴다. 환불된 돈이 정산될 수 있다. | `svc/PaymentRefundService.java:84,172-204,100,460,482` | 코드 확인, Hibernate 1차 캐시 동작은 추정 |
| 6 | P7 | **충전·카드 승인 실패 기록이 롤백되고, PG 승인 뒤 내부 실패에는 보상이 없다.** 실패를 저장한 뒤 같은 예외를 다시 던져 `@Transactional` 전체가 롤백된다(`noRollbackFor` 없음). PG에서는 승인됐는데 지갑·결제 기록이 없다. | `svc/ConfirmChargeService.java:27,76-82,91,150-153`(javadoc `:44-45`와 불일치), `svc/CardPaymentConfirmService.java:67-87,219-226,245-251` | 코드 확인 |
| 6 | N3 | **이미 결제된 주문에 카드 승인이 오면 실제 이중 결제가 난다.** 지갑으로 결제된 주문에 `/card/confirm`이 오면 Toss 승인(실제 돈) → 커밋 때 `order_payment` 유니크 위반 → 전부 롤백, 보상 취소 없음. P8 때문에 성공 메시지는 이미 나간다. | `svc/CardPaymentConfirmService.java:51-87`, V34 `uq_order_payment_order_id` | 코드 확인 |
| 6 | P8 | **카드 결과 이벤트를 outbox 없이 보낸다.** 트랜잭션 안에서 비트랜잭션 Kafka로 보내 성공 메시지는 커밋 전에 나가고, 롤백돼도 실패 메시지가 나간다. | `svc/CardPaymentConfirmService.java:34,87,97-101`, `kafka/KafkaCardConfirmResultEventPublisher.java:72` | 코드 확인 |
| 7 | P5 | **Toss 취소 멱등키가 결제마다 고정**(`paymentKey + "-cancel"`). 같은 카드 결제의 두 번째 부분취소가 첫 응답을 다시 받을 수 있다. 금액이 같으면 실제 취소 없이 성공으로 기록된다. | `infrastructure/client/TossPaymentGatewayImpl.java:100`, 대조 `PaymentRefundService.java:797-801` | 코드 확인, Toss 멱등 동작은 추정 |
| 8 | N4 | **주문 결제 성공 통지가 실패하면 결제 실패로 둔갑한다.** 성공 통지(`:45`)가 `try` 안이라, 지갑 차감이 커밋된 뒤 통지가 실패하면 catch가 FAILED를 order로 보낸다. | `svc/OrderPaymentApiService.java:41-56` | 코드 확인 |
| 8 | P9 | 같은 충전의 동시 확정. `Charge` 조회에 잠금이 없어 지갑에 두 번 입금될 수 있다. | `svc/ConfirmChargeService.java:51-54`, Toss 승인 키 `orderId`(`TossPaymentGatewayImpl.java:49`) | 잠금 없음 확인, 두 번째 Toss 성공 응답은 추정 |
| 8 | P10 | 정산 지급 중복 방지가 조회 후 삽입. 원장 `(reference_type, reference_id)` 유니크가 없다. | `kafka/SellerSettlementPayoutRequestedEventConsumer.java:86-94` | 마이그레이션 grep 확인 |
| 8 | P14 | 회원가입·구매확정 리스너에 DLQ 에러 핸들러가 없다. 반복 실패 시 넘어가면 지갑 미생성, 에스크로 미해제. | `infrastructure/config/KafkaConsumerConfig.java:55-65,88-96` | 설정 확인, 기본 핸들러 동작은 추정 |
| 8 | P15 | 5회 실패한 outbox 이벤트를 되살릴 경로가 없다. 정산 후보 통지가 조용히 멈출 수 있다. | `OutboxJpaRepository.java:39`, `ent/OutboxEvent.java:107-110` | 코드 확인 |
| 8 | P16 | 주문 결제 중복·통지 불일치: (a) 동시 중복 지갑 결제의 패자가 INTERNAL_ERROR 실패 통지를 보냄, (b) 결제와 결과 통지가 따로 커밋됨, (c) 카드 결제는 중복 확인 없이 Toss 승인 후 유니크 위반(N3), (d) 요청 검증 실패만 실패 통지 없이 400. | `svc/OrderPaymentApiService.java:26-27,37,52-55`, `PaymentEventPort.java:18-22` | 코드 확인 |
| 8 | P19 | **반품 배송비 6,000원이 반품 항목마다 공제된다.** order가 항목마다 따로 요청하므로 공제액은 항목 수 × 6,000원이다. 남는 금액(6,000원 미만 항목은 전액)은 HELD로 남아 정산되지 않고 판매자 탈퇴 검사를 영구히 막는다. | `svc/PaymentRefundService.java:60,213,248-264`, order `ReturnInspectService.java:87-92` | 코드 확인 |

### 1-2. 돈 흐름에는 영향이 없는 것 (설계 작업에서 함께 고침)

| # | 문제 | 근거 | 함께 고칠 작업 |
|---|---|---|---|
| P3 | 결제 상태 갱신이 이번 환불을 빼고 합산해 상태 표시가 한 번 늦는다. 이 상태를 읽어 돈을 움직이는 곳은 없다. | `svc/PaymentRefundService.java:143,149,846-860` | O6 |
| P13 | 환불 완료 통지 두 경로 모두 받는 쪽이 없다(order에 없는 엔드포인트 Feign 호출, 구독자 없는 토픽). | `svc/PaymentRefundService.java:862-892`, `OrderClient.java:25` | R6 |
| P17 | 실패한 환불은 같은 취소 요청 ID로 다시 시도할 수 없다. | `svc/PaymentRefundService.java:94-97,102-105` | R3 |
| P18 | 실패 코드 매핑이 `IllegalArgumentException`을 모두 잔액 부족으로 본다. | `svc/OrderPaymentApiService.java:50-51` | O4 |
| P20 | 카드 결제 승인 때 `remainingAmount`에 0을 넣는다. 읽는 곳은 없다. | `svc/CardPaymentConfirmService.java:71-76` | K4 |
---

## 2. 진입점과 바뀌는 것

| 진입점 | 호출 | 바뀌는 것 |
|---|---|---|
| `POST /api/payments/orders` (order Feign) | `OrderPaymentApiService` → `OrderPaymentService.payOrder` | 지갑 차감·원장, 항목별 에스크로 HELD, `EscrowTransaction`(HOLD), `OrderPayment`(WALLET)+배분, outbox 결과 |
| `POST /card/confirm` | `CardPaymentConfirmService` | order Feign 검증, 항목별 `CardTransaction`, Toss 승인, 에스크로 HELD(HOLD 기록 없음), `OrderPayment`(CARD)+배분, Kafka 직접 발행 |
| `POST /charge`, `/charge/fail`, `/confirm` | `CreateChargeService`, `ConfirmChargeFailureService`, `ConfirmChargeService` | `Charge` 생성·리다이렉트 실패·Toss 승인 후 지갑 입금 |
| `POST /withdrawals`, 관리자 `complete`/`fail` | `WithdrawService` | 출금 요청, 지갑 차감/환급 |
| `POST /cancellations` (order Feign) | `PaymentRefundService.requestCancellation` | 환불 기록, 지갑 입금 또는 Toss 취소, 에스크로 차감, 결제 상태, order Feign 통지 |
| `POST /seller/refunds/confirm` (order Feign) | `PaymentRefundService.requestSellerRefund` | 위와 같고 금액 = 에스크로 남은 금액 − 6,000원, outbox 통지 |
| `POST /auctions/bid-fees` | `AuctionDepositService` | 이전 보증금 반환, 새 보증금 잡기. **저장소 안 호출자 없음**(README뿐) |
| Kafka `auction.bid-fee.charge.requested`(배치) | `AuctionDepositBatchService` / 실패 시 건별 | 보증금 잡기·반환, outbox 결과. consumer가 트랜잭션·재시도(`Thread.sleep`)·메시지 조립 |
| Kafka `auction.bid-fee.refund.requested` | `AuctionDepositRefundService` | 보증금 반환 |
| Kafka `member-signed-up` | `WalletCreationService` | 지갑 생성 |
| Kafka `order.purchase-confirmed` | `EscrowReleaseService` | 에스크로 RELEASED, `EscrowTransaction`(RELEASE), 정산 후보 outbox |
| Kafka `settlement.seller-payout-requested` | **Service 없음** (consumer가 저장소 직접) | 판매자 지갑 입금, outbox 결과 |
| outbox 커밋 리스너, 스케줄 2개 | `PaymentOutboxPublisher`(→ `PaymentOutboxProcessor`), `PaymentOutboxRecoveryJob` | outbox 발행·재시도·복구 |
| 조회 API 8개, 내부 탈퇴 검사 1개 | `PaymentSearchService` | 없음 |

발행 토픽 중 `payment.order-refund-result`는 받는 모듈이 없다. `payment.order-payment-result`는 notification만 받는다.

### 도메인 사이 의존

```
회원가입 ─→ [지갑] ←─ 충전 확정 / 출금 / 주문결제(지갑) / 환불(지갑) / 보증금 / 정산 지급
주문결제(지갑·카드) ─→ [에스크로] HELD ─구매확정(수동만)─→ RELEASED ─→ settlement
환불(구매자·판매자) ─→ [에스크로] 차감 → REFUNDED
주문결제(카드) ─→ [CardTransaction 결제] ←─ 환불(카드) [취소 행] + Toss 취소
주문결제 ─→ [OrderPayment+배분] ←─ 환불이 상태 갱신 (수단 판단에는 안 씀)
```

지갑이 가장 안쪽, 그다음 에스크로, 환불이 가장 바깥이다.

---

## 3. 도메인별 행동 → 역할 → 객체

### 3-1. 지갑 (`Wallet`) — 정리됨, 보완만
- **행동**: 잔액을 늘리고 줄이며 원장을 함께 만든다. 지금도 맞다.
- **빠진 역할**: "같은 지갑 변경은 직렬화된다"는 불변식을 아무도 보장하지 않는다(P4).
- **바꿀 것**: 잔액을 바꾸는 조회를 모두 잠금으로(또는 `@Version`). `receiveRefund`/`receiveSettlement`/`returnAuctionDeposit`은 `method-naming.md`가 피하라는 동사(`Wallet.java:68,82,96`).

### 3-2. 에스크로 (`Escrow`) — 설계 결정됨
- **행동**: 보관(`hold`), 풀기(`release(now)`), 줄이기(`refund(Money)`, HELD 전용, 0이면 REFUNDED).
- **지금 어긋난 것**: 팩토리 6개(`Escrow.java:115-315`, 실제 사용 1개), `applyRefundAmount`가 RELEASED도 허용(`:346-372`), `refund(LocalDateTime, LocalDateTime)` 호출 0, `release`가 같은 시각을 두 번 받음, `EscrowReferenceType.ORDER`는 main에서 생성하지 않음(test는 씀).
- **새 객체**:
  - **판매자 에스크로 묶음**(`SellerEscrows` 가칭): 이미 풀린 것 건너뛰기, REFUNDED 제외, 풀린 합계·결과 상태(`EscrowReleaseService.java:54-101`, 같은 식이 `:87,:99` 두 번). 결과 record는 consumer가 버린다(`OrderPurchaseConfirmedEventConsumer.java:53`).
  - **주문 에스크로 묶음**(`OrderEscrows` 가칭): 항목별 환불 배분·주문 일치·합계 대조(`PaymentRefundService.java:450-550`), 판매자 반품 대상 확인(`:184-205`).
- **필드**: PLAN 결정대로. `order_item_id` 유니크 추가 제안(지금 에스크로 유니크 없음).

### 3-3. 주문 결제 (`OrderPayment`, 배분)
- **행동**: 주문 하나를 누가, 얼마를, 어떤 수단으로 냈는지 기록하고 환불 누적으로 상태를 바꾼다. **환불이 돈을 어디로 돌려줄지의 근거**인데 지금 환불은 이걸 읽지 않고 카드 거래 개수로 추측한다(`PaymentRefundService.java:351-372`).
- **어긋난 것**: 중복 결제를 에스크로 존재로 판단(`OrderPaymentService.java:59-63`), 누적 환불을 Service가 합산(P3), `REQUESTED`/`FAILED`/`MIXED` 생성 경로 없음, 배분 두 테이블은 쓰기만 함(조회 메서드·getter main 0), 결제 기록 생성이 지갑·카드 경로에 한 벌씩.
- **새 객체**: **결제 항목 묶음**(`PaymentLines` 가칭) — 비어 있지 않음, 항목 중복 없음, 판매자 필수, 금액 > 0, 합계 = 총액. 지금 세 곳에 중복(`OrderPaymentApiService.java:108-134`, `OrderPaymentService.java:144-164`, `CardPaymentConfirmService.java:132-157`). 에스크로 목록 생성도 맡는다.
- **행동 후보**: `OrderPayment`가 배분과 함께 생성, `refund(Money, now)`로 누적, `refundMethod()`, 구매자 확인.

### 3-4. 충전 (`Charge`)
- **행동**: PG 충전 한 건의 요청·승인·실패. **승인 응답이 내 요청과 맞는지 판단**도 맡아야 한다.
- **어긋난 것**: 대조를 Service가 함(`ConfirmChargeService.java:54-66,130-144,162-170`), `isPending` 검사 중복(`:54-56`), 리다이렉트 실패 판단을 getter로(`ConfirmChargeFailureService.java:66-68`, `isRedirectFailed()` 있음), `cancel()`·`CANCELLED`·`isSuccess()` 호출 0, pgOrderId 규칙이 Service에(`CreateChargeService.java:71-73`), `walletId`는 `findByWalletId` 유일 사용처.
- **새 객체**: **PG 승인 값 객체**(`PgApproval` 가칭: paymentKey, orderId, 금액, 시각, 수단, 은행코드). `Charge.approve(approval)`이 대조와 전이를 함께.

### 3-5. 카드 결제 (`CardTransaction`)
- **행동**: PG 결제 한 건(paymentKey 하나)과 그 부분 취소들. **"남은 취소 가능 금액"을 아는 객체가 없다.**
- **어긋난 것**: PG 결제 한 건을 항목 수만큼 행으로 쪼개고, 취소 때 Service가 다시 모아 paymentKey 일치를 확인(`PaymentRefundService.java:781-795`), 남은 금액을 Map으로 계산(`:676-755`), 취소 행을 PENDING으로 만들자마자 approve(`:803-832`), `remainingAmount`·`failureCode`(항상 null)·`cancelScope`·`reason` 읽는 곳 없음, `CardTransactionType.REFUND` 사용 0, 승인 응답 대조가 Service에(`CardPaymentConfirmService.java:198-217`).
- **새 객체(결정 필요)**: (a) 원 결제 행이 `cancel(Money)`로 자기 `remainingAmount`를 관리, 또는 (b) 같은 paymentKey 묶음 `CardPayment`가 취소 합계로 계산하고 컬럼을 없앤다.

### 3-6. 환불 (`PaymentRefund`, 항목, 배분)
- **행동**: 취소·반품 요청 하나를 받아 원 결제 수단으로 돌려주고, 판매자 몫을 줄이고, 결과를 기록한다. 안쪽이 정리되면 Service는 조회 → `PaymentRefund.create` → 수단별 실행 → 에스크로 묶음 환불 → 결제 상태 → 저장·통지만 남는다.
- **어긋난 것**: REQUESTED → PROCESSING → 결과가 한 트랜잭션 안(커밋되는 첫 상태 규칙 위반), 항목 상태는 언제나 환불 상태 복사(`:834-844`), `PaymentRefundItem.markSucceeded`가 이미 성공이면 조용히 return(`PaymentRefundItem.java:91-93`, 이름 규칙 위반), 결제 수단 enum 3개(`OrderPaymentMethod`, `PaymentAllocationMethod`, `PaymentRefundMethod`), MIXED 경로(`:576-624`)는 정상 흐름에서 도달하지 않음(추정), `timeProvider.now()` 8곳, 중첩 `CompletionFlow`.
- **새 객체**: **반품 배송비 정책**(`ReturnShippingFee` 가칭). 수단별 실행은 MIXED가 사라지면 WALLET/CARD 둘 — enum 분기로 충분한지, 전략으로 갈지 결정.

### 3-7. 경매 보증금 (`AuctionDeposit`, `AuctionDepositLedger`)
- **행동**: 경매 하나에 최고입찰 보증금을 하나만 잡고, 새 최고입찰이나 반환 요청이 오면 돌려준다.
- **어긋난 것**: 같은 규칙이 세 곳(`AuctionDepositService.java:36-113`, `AuctionDepositRefundService.java:33-66`, `AuctionDepositLedger.java:70-92`) — 반환은 Service가 지갑과 보증금을 짝지어 호출. 원장 ID를 되받아 저장(`AuctionDeposit.java:44-48`, main에서 읽는 곳 0). 원장 `reference_id`가 auctionId라 원장에서 보증금 건을 구분하지 못함. `longValueExact()` 6곳. 중첩 record 4개. 낙찰 후 끝 상태 없음(auction 쪽 확인 필요). 이름이 "보증금"과 "수수료(bid fee)"로 섞임.
- **방향**: 단건도 `Ledger` 한 건 처리로 통일, 반환을 한 행동으로, 금액 `Money`.

### 3-8. 정산 지급
- **행동**: settlement가 정한 금액을 판매자 지갑에 한 번만 입금하고 결과를 알린다.
- **어긋난 것**: consumer가 저장소·지갑을 직접 다룸(계층 위반), 지갑 잠금 없음(P4), 중복 방지 DB 제약 없음(P10). 검증 실패는 결국 DLQ로 간다(정상). `IllegalArgumentException`은 재시도 없이, null 검사의 NPE와 역직렬화 실패 감싸기(`:127,132`)는 재시도 후 간다.
- **새 객체**: 정산 지급 Service.

### 3-9. 출금 — 정리됨. 남은 문제 거의 없음.

### 3-10. 발행·포트·공통
- 바깥 의존 인터페이스 4개(`TossPaymentGateway`, `OrderPaymentValidationGateway`, `OrderRefundNotificationGateway`, `CardConfirmResultEventPublisher`)가 `domain/service`에 있다. 규칙상 `application/port`.
- outbox 저장 경로가 Port 1벌, consumer 직접 2벌, 직접 발행 1벌로 나뉨.
- `OutboxEvent.create`와 어댑터가 `UUID.randomUUID()`·`now()`를 직접 부름. `markPublished` 호출 0.
- 회원가입 검증에 충전 예외(`InvalidChargeRequestException`) 사용. 컨트롤러의 역할 판단 방식 두 가지(`PaymentController.java:237,342` vs `RoleGuard`).
- 안 쓰는 저장소 메서드·토픽 상수 다수(5장 X).

### 오탐으로 뺀 것
Command·이벤트 null 검사, 페이지 크기 검증, 조회 DTO 변환, `WalletCreationService`의 유니크 충돌 재조회, outbox 선점 로직.

---

## 4. 사용자가 정할 것 (작업 순서에 영향이 큰 것부터)

| # | 질문 | 관련 |
|---|---|---|
| D1 | 구매확정 경로를 누가 어떻게 고치나? 자동 확정(P1)은 order가 `purchase-confirmed`(AUTO)를 보낼지 payment가 스스로 풀지, 반품 중 항목(N2)은 order가 이벤트에서 빼거나 payment가 반품 중 에스크로를 건너뛸지 | P1, N2, E |
| D2 | 지갑 동시성: 모든 잔액 변경을 `ForUpdate`로 통일할지, `@Version`을 추가할지 | P4, W1 |
| D3 | 외부 PG 호출과 트랜잭션: Toss 호출을 트랜잭션 밖으로 뺄지, 실패 기록을 별도 트랜잭션으로 남길지, PG 승인 후 내부 실패에 보상 취소를 할지 | P2, P7, 환불 상태 설계 |
| D4 | 내부 API(`/orders`, `/cancellations`, `/seller/refunds/confirm`, `/auctions/bid-fees`)를 `/internal`로 옮길지, 인증 헤더와 대조할지 | P6, N1 |
| D5 | 혼합 결제(지갑+카드) 계획이 있나? 없으면 MIXED 환불 경로·`MIXED` 값·배분 두 테이블을 지울지 | 3-3, 3-6 |
| D6 | `OrderPayment`가 누적 환불액을 컬럼으로 가질지, 순서만 고칠지 | P3 |
| D7 | 카드 남은 취소 가능 금액: 원 결제 행의 `remainingAmount` vs paymentKey 묶음 계산 | 3-5, P20 |
| D8 | 환불 상태: REQUESTED/PROCESSING을 없애고 결과 상태로 바로 만들지(D3에 따름), 항목 상태를 없앨지, FAILED 재시도를 허용할지 | 3-6, P17 |
| D9 | 환불 완료 통지 두 경로를 없앨지, outbox 한 경로로 살릴지 | P13 |
| D10 | 보증금 원장 `reference_id`를 보증금 ID로 바꿔 역참조 컬럼을 없앨지, 낙찰 보증금의 끝 상태 | 3-7 |
| D11 | 결과 ID 역참조(배분의 원장 ID 등)를 유지할지 | 3-3, 3-7 |
| D12 | 호출자 없는 `bid-fees` API, 에스크로 이력 API, `PendingSellerIncome.updatedAt`을 프론트가 쓰는지 | 5장 |
| D13 | 에스크로 묶음을 판매자용·주문용 하나로 할지 | 3-2 |
| D14 | DB에 `CANCELLED`, `REQUESTED/FAILED`, `ORDER` 같은 쓰지 않는 값의 데이터가 있는지(삭제 전 마이그레이션 검사) | 정리 전반 |

---

## 5. 작업 목록 (전부)

순서: 0단계(안전망·버그) → 지갑 → 에스크로 → 충전 → 카드 → 주문 결제 → 환불 → 보증금 → 정산 지급 → 정리. 종류: 버그 / 설계 / 정리.

### 0단계: 안전망과 돈이 어긋나는 문제 (1-1 순위순)

| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| T1 | 돈이 움직이는 진입점 7개에 특성 테스트 | `payment/src/test` 목록 | 안전망 | - |
| T2 | 내부용 API 접근 제한(`/orders`, `/cancellations`, `/seller/refunds/confirm` 다건, `/auctions/bid-fees`) | P6, N1 | 버그(보안) | D4 |
| T3 | 환불 검증을 돈 이동 앞으로, 실패 시 롤백 | P2 | 버그 | D3 |
| T4 | 구매확정 경로: 자동 확정 이벤트 누락, 반품 중 항목 풀림(order) | P1, N2 | 버그 | D1 |
| T5 | 지갑 잠금 통일(= W1) | P4 | 버그 | D2 |
| T6 | 에스크로 잠금: 풀기 조회 잠금(= E1), 판매자 반품은 잠금 뒤 조회 | P11, P12 | 버그 | - |
| T7 | PG 승인 실패 기록·보상, 카드 이중 결제, 카드 결과 outbox(= C1, C2, K1~K3) | P7, N3, P8 | 버그 | D3 |
| T8 | Toss 취소 멱등키를 환불 ID 기반으로 | P5 | 버그 | - |
| T9 | 성공 통지 실패가 결제 실패로 둔갑하는 것(= O3) | N4 | 버그 | - |
| T10 | 반품 배송비 공제 기준(요청당/항목당/주문당)과 남는 금액 처리 | P19 | 버그 | PLAN 미결 |

### 지갑 (W)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| W1 | 잔액 변경 조회 잠금 통일(4곳) | P4 | 버그 | D2 |
| W2 | 메서드 이름 `receive`/`return` 변경 | `Wallet.java:68,82,96` | 정리 | 이름 확정 |
| W3 | 바깥 의존 인터페이스 4개를 `application/port`로 | `domain/service/*` | 설계 | `TimeProvider`·`IdentifierGenerator` 위치 |
| W4 | 중첩 타입 최상위로(`TossPaymentGateway` record 2, `AuctionDepositLedger` record 4, `CompletionFlow`, `PendingRequest`) | 각 파일 | 정리 | - |

### 에스크로 (E)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| E1 | 풀기 조회에 주문 단위 잠금 | P11 | 버그 | - |
| E2 | `refund(Money)` HELD 전용 | `Escrow.java:346-372` | 설계(결정됨) | - |
| E3 | `Escrow.hold` 하나로, 안 쓰는 팩토리·`refund(LocalDateTime,…)` 삭제, `release(now)` | `Escrow.java:115-340` | 정리 | - |
| E4 | 필드 정리·`Money`·`order_item_id` + 마이그레이션(ORDER 데이터 검사), `order_item_id` 유니크 | PLAN | 설계(결정됨) | D12, D14 |
| E5 | 판매자 에스크로 묶음으로 풀기 판단 이동 | `EscrowReleaseService.java:54-101` | 설계 | D13 |
| E6 | 주문 에스크로 묶음으로 환불 배분·검증 이동 | `PaymentRefundService.java:450-550` | 설계 | D13 |
| E7 | `EscrowTransaction` 제거(엔티티·저장소·enum·DTO·API·테이블) | PLAN | 정리(결정됨) | D12 |
| E8 | 구매확정 consumer javadoc("AUTO 차단")과 코드 불일치, `ConfirmationType.AUTO` | `OrderPurchaseConfirmedEventConsumer.java:17-20,41-44` | 정리 | D1 |
| E9 | 회원가입·구매확정 리스너 DLQ | P14 | 버그 | - |

### 충전 (C)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| C1 | 승인 실패 기록 롤백 | P7 | 버그 | D3 |
| C2 | PG 승인 후 내부 실패 보상 | P7 | 버그 | D3 |
| C3 | `Charge` 잠금 조회 | P9 | 버그 | - |
| C4 | `PgApproval` + `Charge.approve(approval)`로 대조 이동, `isPending` 중복 제거 | `ConfirmChargeService.java:54-66,130-144,162-170` | 설계 | 카드와 공유 여부 |
| C5 | 리다이렉트 실패 판단을 `Charge`로(`isRedirectFailed` 사용) | `ConfirmChargeFailureService.java:32-37,58-68` | 정리 | - |
| C6 | pgOrderId 규칙을 `Charge.create`로, `walletId` 존폐 | `CreateChargeService.java:53,71-73` | 정리 | - |
| C7 | `cancel()`·`CANCELLED`·`isSuccess()` 삭제 | 호출 0 | 정리 | D14 |
| C8 | 금액 `Money` | `Charge.java:38-42` | 설계 | - |

### 카드 (K)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| K1 | 결과 이벤트를 outbox(`PaymentEventPort`)로 | P8 | 버그 | - |
| K2 | 승인 실패 기록 롤백, PG 승인 후 보상 | P7 | 버그 | D3 |
| K3 | 중복 결제: Toss 호출 전 `OrderPayment` 존재 확인 | P16(c) | 버그 | - |
| K4 | 남은 취소 가능 금액을 맡는 객체 + `remainingAmount` 값 오류 | 3-5, P20 | 설계 | D7 |
| K5 | 승인 응답 대조를 도메인으로 | `CardPaymentConfirmService.java:198-217` | 설계 | C4와 공유 |
| K6 | 취소 행을 SUCCESS로 바로 생성 | `PaymentRefundService.java:803-832` | 정리 | - |
| K7 | 안 쓰는 필드·enum 정리(`REFUND`, `failureCode`, `CardTransactionReferenceType`, `cancelScope`·`reason`) | 3-5 | 정리 | PG 감사용으로 남길지 |

### 주문 결제 (O)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| O1 | `PaymentLines`로 항목 검증 3곳 통합, 에스크로 목록 생성 | 3-3 | 설계 | - |
| O2 | 중복 결제 판단을 `OrderPayment` 존재로, 동시 중복 시 실패 통지 방지 | P16(a) | 버그 | 중복이면 기존 성공 결과 반환? |
| O3 | 결제와 통지를 한 트랜잭션으로, 검증 실패 통지 통일 | P16(b)(d) | 설계 | - |
| O4 | 실패 코드 매핑 정리 | P18 | 버그 | - |
| O5 | `OrderPayment`가 배분과 함께 생성, 지갑·카드 경로 결제 기록 중복 제거 | 3-3 | 설계 | D5, D11 |
| O6 | `OrderPayment`가 누적 환불·환불 수단·구매자 확인을 맡음 | 3-3 | 설계 | D6 |
| O7 | 안 쓰는 상태·값 삭제(`REQUESTED`, `FAILED`, `MIXED`), `toAmount`·`quantity` | 3-3 | 정리 | D14 |
| O8 | 금액 `Money` | `OrderPayment.java:35-36` | 설계 | - |

### 환불 (R)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| R1 | 환불 수단을 `OrderPayment`에서, MIXED 경로 제거 | 3-6 | 설계 | D5 |
| R2 | `PaymentRefund.create`가 총액·카드 사유 검사 | `PaymentRefundService.java:108-110,340-349,374-386` | 설계 | - |
| R3 | 상태 정리(REQUESTED/PROCESSING, 항목 상태, `markSucceeded` 조용한 return), FAILED 재시도 | 3-6, P17 | 설계 | D8 |
| R4 | 판매자 반품: 잠금 뒤 금액 산정, 구매자는 `OrderPayment`에서, 배송비 정책 객체 | P12, P19 | 설계 | 배송비 처리(PLAN 미결) |
| R5 | 수단별 실행 분리(enum 분기 또는 전략) | `PaymentRefundService.java:404-419` | 설계 | D5에 따름 |
| R6 | 완료 통지 정리, `CompletionFlow` 제거 | P13 | 정리 | D9 |
| R7 | `timeProvider.now()` 한 번 | 8곳 | 정리 | - |
| R8 | 안 쓰는 저장소 메서드 삭제 | `findLatestByOrderId`, `findByRefundId`, 배분 `findAllByRefundId` | 정리 | - |

### 경매 보증금 (A)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| A1 | 반환·잡기 규칙 세 벌을 `Ledger` 하나로, 반환을 한 행동으로 | 3-7 | 설계 | 단건 경로 유지 여부 |
| A2 | 원장 참조를 보증금 ID로, 역참조 컬럼·`updatedAt` 제거 | 3-7 | 설계 | D10 |
| A3 | 금액 `Money`, `longValueExact()` 6곳 | 3-7 | 설계 | PLAN 0단계 소수 금액 방침 |
| A4 | 낙찰 보증금 끝 상태 | `AuctionDepositStatus.java` | 설계 | D10, auction 확인 |
| A5 | consumer의 트랜잭션·재시도·메시지 조립을 Service로 | `AuctionBidFeeChargeRequestedEventConsumer.java:127-170,256-274` | 설계 | 배치 성능(PR #5) 유지 |
| A6 | 호출자 없는 `bid-fees` API 제거 | `PaymentController.java:103-117` | 정리 | D12 |
| A7 | 반환 요청에 보증금이 없거나 HELD가 아니면 조용히 성공하는 것의 의도 확인 | `AuctionDepositRefundService.java:37-45` | 정리 | - |
| A8 | "수수료(bid fee)"와 "보증금" 이름 통일 | 예외·로그·이벤트 이름 | 정리 | auction 계약 |

### 정산 지급 (S)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| S1 | consumer 로직을 정산 지급 Service로(계층 위반 해소) | `SellerSettlementPayoutRequestedEventConsumer.java:32,84-119` | 설계 | - |
| S2 | 원장 `(reference_type, reference_id)` 부분 유니크 | P10 | 버그 | - |
| S3 | 정산 유형 매핑을 enum으로 | `:224-229` | 정리 | - |

### 발행·정리 (X)
| # | 작업 | 근거 | 종류 | 결정 |
|---|---|---|---|---|
| X1 | outbox 경로 통일(`PaymentEventPort`) | 3-10 | 설계 | - |
| X2 | `OutboxEvent`·어댑터의 ID·시각 주입, `markPublished` 삭제 | `OutboxEvent.java:94,100,114-118` | 정리 | - |
| X3 | FAILED outbox 재처리 경로 | P15 | 버그 | 운영자 재처리 필요 여부 |
| X4 | 이벤트 검증 예외 종류 정리 | `MemberCreatedEventConsumer.java:59-90`, `WalletCreationService.java:73-80` | 정리 | - |
| X5 | 컨트롤러 역할 판단을 `RoleGuard`로 | `PaymentController.java:237-239,342-344` | 정리 | - |
| X6 | 안 쓰는 저장소 메서드·토픽 상수 삭제 | `KafkaTopics.java:8,13` 등 | 정리 | - |

---

## 6. 확인하지 못한 것
- Toss의 멱등키 동작(P5, P9), Spring Kafka 기본 에러 핸들러 동작(P14), 네트워크 앞단 차단(P6).
- DB에 쓰지 않는 enum 값의 데이터가 있는지(D14).
- 프론트가 `bid-fees`, 에스크로 이력 API, `updatedAt` 응답 필드를 쓰는지(D12).
- order가 반품을 나눠 요청할 수 있는지(P19), auction이 낙찰 보증금을 어떻게 끝내는지(A4).
- 보증금 반환 consumer가 예외를 `RuntimeException`으로 감싸 재시도 안 함 분류가 원인 예외까지 따라가는지(`AuctionBidFeeRefundRequestedEventConsumer.java:50-54`).
