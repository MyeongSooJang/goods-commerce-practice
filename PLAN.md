# 도메인 리팩터링 계획

목표: 비즈니스 판단은 도메인(엔티티, 값 객체, 정책 객체)이 하고, Service는 조회 → 도메인 호출 → 저장/발행만 하는 구조로 모듈을 하나씩 정리한다.

- 진행 절차: `oop-principles` 스킬의 `references/refactoring-workflow.md` (행동 지도 → 설계 → Service 스캔 → 하나씩 옮기기 → 검증 → 이유별 커밋)
- 코드 규칙: `.claude/rules/java-oop.md`, `.claude/rules/method-naming.md`
- 설계 결정(책임, 상태와 전이, 불변식, 행동)은 사람이 정하고, 도메인 하나에 PR 하나를 원칙으로 한다.

## 순서를 정한 기준

1. 돈이 흐르는 경로부터 정리한다 (버그 비용이 가장 크다).
2. 다른 도메인이 기대는 안쪽 도메인부터 정리한다.
3. 여러 서비스가 함께 바뀌는 계약(금액 타입 등)은 각 모듈 정리가 끝난 뒤 맞춘다.
4. 맥락이 이어지도록 진행 중인 모듈(payment)을 먼저 마무리한다.

## 시작 시점 수치 (2026-12-11)

| 모듈 | Service 줄 수 | getter 판단 | Service의 `throw` | 로직이 있는 consumer | 250줄 넘는 Service |
|---|---|---|---|---|---|
| payment | 2,851 | 13 | 113 | 1 | `PaymentRefundService`(930), `CardPaymentConfirmService`(289), `PaymentSearchService`(256) |
| member | 2,543 | 22 | 91 | - | `AccountVerificationService`(448), `KakaoOAuthService`(334), `MemberService`(320), `AuthService`(273) |
| order | 1,281 | 10 | 18 | - | - |
| ai | 1,138 | 2 | 19 | 1 | - |
| settlement | 1,069 | 10 | 33 | - | `SettlementPayoutService`(396), `MonthlySettlementService`(283) |
| product | 865 | 4 | 7 | 3 | - |
| notification | 715 | 1 | 21 | - | `NotificationService`(618) |
| auction | 401 | 3 | 1 | 4 | - |
| cart | 197 | 0 | 2 | - | - |

getter 판단·`throw`는 grep 후보 개수라 오탐이 섞여 있다. "로직이 있는 consumer"는 Kafka consumer가 Repository를 직접 다루는 곳이다(outbox 발행 클래스 제외).

## 완료

- [x] payment 지갑 — PR #8: `Money`, 잔액 변경과 원장 기록을 `Wallet` 행동으로 묶음 (V108, V109)
- [x] payment 출금 — PR #8, #9: 출금 정책·상태 전이를 도메인으로, 관리자 완료·실패 API, `REQUESTED` 제거, `BankAccount`, 탈퇴 검사 `exists` 조회 (V110, V111)
- [x] payment 출금 구조 정리 — PR #20(머지 대기): 계좌 보호를 `WithdrawAccountProtectionPort.protect/reveal`로, `Wallet.withdraw/refundWithdrawal`이 `WithdrawRequest`를 받음, `BankCode`·관리자 송금 계좌 조회 API, 중복 컬럼(`wallet_id`, 시각 둘) 삭제(V122~V124), 응답 DTO를 `WithdrawRequestResult/Response`로 바꾸고 `failureReason` 추가. 후속은 '출금 후속'
- [x] 리팩터링 규칙·절차 문서화 — PR #10
- [x] payment 카드 — PR #13~#16(2026-12-15): `OrderCardPayments`로 카드 환불 판단 이동, 카드 승인을 접수 → 토스 호출 → 결과 반영으로 분리하고 중복 요청 방어(`CardPaymentGroup`), `PENDING` 결제 복구 스케줄러, 토스 응답 원문 `pg_payment_record`, 카드·환불 경로 금액을 `Money`로 통일, 요청 검증을 Command·값 객체로 이동 (V117~V120). 목표 모델(`CardPayment`/`CardCancel`)과는 다른 구조로 진행했다
- [x] payment Service 판단·계산 이동 — PR #17: 환불·카드 복구·지갑 입출금의 getter 판단을 도메인으로, `SettlementPayoutService` 신설(consumer는 변환만), `OrderPaymentLines.validatePayableAmount`로 주문 결제 라인 검증 통합
- [x] payment 엔티티 ID 통일 — PR #18: 엔티티 ID를 `id`로, `AssignedIdEntity`(`Persistable`)로 신규 저장 시 불필요한 SELECT 제거, `IdGenerator` 구체 클래스로 통합
- [x] payment 지갑 생성 흐름 — PR #19: member outbox로 가입 이벤트 유실 방지(V121), payment `member-signed-up.dlq`, 지갑 지연 생성 `findOrCreateWallet`, 요청 검증 규칙 문서(`.claude/rules/request-validation.md`)
- [x] payment 에스크로 — PR #12: `Escrow.hold/release/refund`(환불은 HELD에서 남은 금액 전체만), `OrderEscrows`, `Money`(BIGINT), `order_item_id` 유니크, `EscrowTransaction` 제거(이력 API는 `EscrowEvents`가 에스크로에서 구성), 반품 배송비 공제 삭제 (V112~V115). 아래 '에스크로 설계'와 다른 점: `refunded_at` 유지, `refunded_amount` 삭제, 환불은 항목 전액만
- [x] settlement 정산 단일화 — PR #21(프론트 PR #20, 2026-12-19): 월 정산·부분 정산·`PENDING` 제거, 판매자 요청 기반 단일 정산, payment 내부 API Feign 지급, `Money`(BIGINT), 옛 Kafka 지급 경로·유형별 원장 유형 정리, 판매자 알림 복구 (V125~V128). 후속은 '다음 작업 순서'와 '2단계 2-2'
- [x] 정산 입금 동시성 보강 + payment Service 간 호출 제거(2026-12-19): `SettlementPayoutService`가 지갑 `ForUpdate` 락 뒤에 중복을 확인, V129 `wallet_transaction(reference_id)` 부분 유니크 인덱스(`reference_type='SETTLEMENT'`), 동시 입금 통합 테스트. `OrderPaymentApiService`를 `OrderPaymentService`에 합치고(`holdPayment`만 `TransactionTemplate`), 카드 승인은 검증 게이트웨이 직접 호출, 지갑 find-or-create는 `WalletRepository` default 메서드로. **배포 전 확인**: 운영 DB에 같은 정산의 중복 `SETTLEMENT` 원장이 있으면 V129가 실패하므로 `GROUP BY reference_id HAVING COUNT(*)>1`로 먼저 조회. **알려진 간헐 실패**: `CardPaymentCharacterizationTest`(변경 전에도 발생, 배경 스레드가 같은 Mockito 목을 건드려 스텁이 꼬이는 것으로 추정 — `OrderPaymentRollbackTest`가 같은 원인이어서 DB 제약 방식으로 바꿔 해결)

## 다음 작업 순서 (2026-12-19 정리)

1. ~~**정산 입금 동시성 보강**~~ — 완료(2026-12-19, 아래 1단계 기록). 남은 지갑 변경 경로의 락 통일은 T5에서 잇는다
2. **보안 2건**: `SettlementOpsController`(`/api/settlements/failed-payout/manual-retry`)에 권한 검사가 없다(게이트웨이 차단 여부부터 확인). 출금 계좌 암호화 키 기본값 제거(비어 있으면 기동 실패, '출금 후속 보안')
3. **게이트웨이·배포 설정 확인**: `/api/settlements/**` 라우팅과 프론트 연동, Jenkins·docker-compose의 settlement용 `SERVICES_PAYMENT_URL`. 서비스를 따로 띄워서만 검증했다
4. **구매확정 → 에스크로 해제 경로(T4)**: 7일 자동 확정이 이벤트를 안 보내 정산 후보가 안 생기고, 수동 확정이 반품 중 항목까지 푼다. 설계는 D1. order + payment, 별도 PR
5. **정산 후속 정리**(2단계 2-2 '남은 것'): 지급 실패 알림(정책 결정 필요), 알림 이벤트 계약, `hasPendingSettlement` 이름, 옛 정산 문서, 프론트 탭 이름, `settlement_year`·`settlement_month`
6. **payment 마무리 큰 줄기**(1단계): 지갑 락 통일(T5), 환불 검증 순서(T3), 환불 서비스 정리, 충전·주문 결제 도메인화. 도메인 하나에 PR 하나

## 0단계: 시작 전 확인

- [x] 로컬 인프라로 V111 마이그레이션(`./gradlew :db-migration:bootRun`)과 payment 기동 확인 — 2026-12-14 V108~V111 적용, 특성 테스트로 payment 컨텍스트 기동 확인. 새 `exists` 쿼리 자체는 아직 실행해 보지 않음
- [ ] 소수 금액 방침 결정: 상품 가격·입찰가 입력에서 소수를 막을지(`@Digits(fraction = 0)`). order·auction·product에 금액 값 객체를 도입하기 전에 정한다

## 1단계: payment 마무리

근거와 file:line, 도메인별 행동 → 역할 → 객체 분석은 `PAYMENT-BEHAVIOR-MAP.md`(2026-12-13). 아래 ID(P·N·D·T·W·E·C·K·O·R·A·S·X)는 그 문서의 번호다. 실행·DB로 재현한 것은 없으므로 각 버그는 고치기 전에 테스트로 먼저 재현한다.

### 1-0. 리팩터링 전: 안전망과 돈이 어긋나는 문제 (우선순위순)

- [x] T1 돈이 움직이는 쓰기 진입점 7개에 특성 테스트(`/card/confirm`, `/cancellations`, `/seller/refunds/confirm`, `/charge/fail`, 구매확정·보증금 반환·정산 지급 consumer) — PR #11 머지(1326fa5c). `payment/src/test/.../characterization`, 17개. 결과(잔액·에스크로·응답·outbox)만 검증
- [x] T2 내부용 API를 사용자가 직접 부를 수 있던 문제 — PR #23(2026-12-30): `/orders`, `/cancellations`, `/seller/refunds/confirm`을 `/internal/payments/...`로 옮기고 호출자 없는 `POST /auctions/bid-fees`는 삭제. 구매자가 `/cancellations`를 직접 불러 환불만 받고 주문은 `CONFIRMED`로 남는 것을 재현한 뒤 404로 막힌 것을 확인했다. 다른 환경이 없어 옛 경로를 남기지 않았으므로 payment와 order를 함께 배포한다. payment 포트(8082)가 바깥에 열려 있으면 게이트웨이를 거치지 않고 `/internal`에 닿으므로 배포 때 막아야 한다 (P6, N1 → D4)
- [ ] T3 환불 검증이 돈 이동 뒤에 있고, 실패해도 그때까지 한 지갑 입금·Toss 취소가 커밋된다 (P2 → D3)
- [ ] T4 구매확정 경로(원인 order): 7일 자동 확정은 이벤트를 안 보내 에스크로가 풀리지 않고, 수동 확정은 반품 중 항목의 에스크로까지 푼다 (P1, N2 → D1). 순서: payment가 항목 ID 목록이 있는 이벤트와 없는 이벤트를 모두 받게 배포 → order가 자동 확정에서도 이벤트를 보내고 항목 ID 목록을 담게 배포 → payment의 옛 형식 처리 삭제
- [x] T5 지갑을 잠금 없이 바꾸는 4곳 — PR #24(머지 대기, 2026-12-30): 주문 결제·환불·충전 승인을 `findByMemberIdForUpdate`로 통일(정산 지급은 2026-12-19에 완료). 수정 전 코드에서 동시 결제 4건이 1건만 차감되고 동시 환불 4건이 1건만 입금되는 것을 재현했다. 주문 결제는 지갑을 잠근 뒤 중복을 확인하고, 충전은 `Charge`도 잠가 같은 충전의 이중 입금(P9)을 막았다. 잠금 조회가 요청 안에서 먼저 읽은 값을 돌려주지 않도록 `open-in-view`를 껐다 (P4 → D2)
- [ ] T6 에스크로 잠금: 풀기 조회에 잠금 없음, 판매자 반품은 잠금 전에 읽은 엔티티로 계산해 다른 환불 차감을 덮어씀 (P11, P12)
- [ ] T7 PG: 승인 실패 기록이 롤백됨, 승인 뒤 내부 실패에 보상 없음, 지갑 결제된 주문에 카드 승인 시 이중 결제, 카드 결과 이벤트가 outbox 없이 커밋 전 발행 (P7, N3, P8 → D3)
- [ ] T8 Toss 취소 멱등키가 결제마다 고정이라 두 번째 부분취소가 실제 취소 없이 성공 처리될 수 있음 (P5)
- [ ] T9 주문 결제 성공 통지가 실패하면 지갑 차감 뒤 FAILED가 통지됨 (N4)
- [x] T10 반품 배송비 6,000원 공제를 삭제(2026-12-15 결정, PR #12). 판매자 반품도 항목 금액 전체를 환불한다. 이미 공제되어 `HELD`로 남은 기존 6,000원 잔액은 운영 DB에서 따로 정리해야 한다 (P19)
- [ ] 그 밖의 버그 의심: P10(정산 지급 중복 방지 DB 제약 없음), P14(회원가입·구매확정 리스너 DLQ 없음), P15(FAILED outbox 복구 경로 없음), P16(중복 결제 통지 불일치)

### 1-1. 정할 것

- [x] D1 구매확정 경로(2026-12-13): 구매확정은 order가 가진 사실이므로 order가 알린다. 자동 확정 스케줄러도 `order.purchase-confirmed`를 `AUTO`로 보내고, 이벤트에 확정된 주문 항목 ID 목록을 담는다(반품 중 항목은 order가 뺀다). payment는 받은 항목의 에스크로만 푼다. payment가 7일을 직접 세지 않는다(order 규칙 복제, 반품 상태를 모름)
- [x] D2 지갑 동시성(2026-12-13): 비관적 락(`findByMemberIdForUpdate`)으로 통일. 본인 외에도 정산 지급·환불 입금·경매 보증금 반환처럼 다른 경로가 같은 지갑을 바꾸기 때문이다. 한 트랜잭션에서 지갑 둘을 잠글 때는 회원 ID 순서로 잠근다(배치 경로 방식). 건별 보증금 경로는 "이전 입찰자 → 새 입찰자" 순서라 데드락 가능 → A1에서 `Ledger`로 합치며 해결
- [x] D3 PG 호출과 트랜잭션(2026-12-13): 의도 커밋 → PG 호출 → 결과 커밋. 아래 'PG 호출과 트랜잭션 설계'
- [x] D4 내부용 API(2026-12-13): 서비스 사이 호출 전용 API는 `/internal/payments/...`로 옮긴다. 게이트웨이에 `/internal/**` 라우팅이 없어 바깥에서 닿지 않는다(member의 `/internal/payments/sellers/{id}/withdrawal-summary`와 같은 방식). 사용자가 직접 부르는 API(`/charge`, `/confirm` 등)는 `@CurrentMember`로 본인 확인을 한다
- [x] D5 혼합 결제 유지(2026-12-13). 주문 전체를 금액으로 나누는 방식, 부분 환불은 카드 먼저(2026-12-14 지갑 먼저에서 변경). 결제 API는 나중에 만들고 이번에는 구조만 준비한다. 아래 '결제 수단과 환불 설계'
- [x] D6 누적 환불액(2026-12-14): 컬럼을 따로 두지 않고 `OrderPayment`의 배분마다 남은 환불 가능 금액을 둔다. 혼합 결제·카드 먼저 환불에 수단별 남은 금액이 필요하고, 전체 누적은 그 합으로 나온다
- [x] D7 카드 남은 취소 가능 금액(2026-12-14): 카드 결제(PG 결제 한 건)가 남은 금액을 컬럼으로 갖고 취소할 때 줄인다(환불 계획이 자주 읽고, 락으로 보호). 기존 항목별 행을 옮기는 방식은 운영 데이터 양을 보고 카드 작업 때 정한다
- [x] D8 환불 상태(2026-12-14): REQUESTED 제거(처음 커밋되는 상태가 PROCESSING), 항목 상태·실패 사유 제거(언제나 부모와 같음), 같은 취소 요청 ID의 FAILED는 다시 처리할 수 있게 한다
- [x] D9 환불 완료 통지(2026-12-30 변경): order Feign 통지만 없애고 `payment.order-refund-result`는 살린다. 카드 취소 결과가 불명이면 order는 Feign 응답으로 최종 결과를 알 수 없어, 돈은 환불됐는데 주문은 취소되지 않는 문제가 있었다. payment는 성공·실패 모두 보내고(`orderCancelRequestId` 포함), order는 `CANCEL_PROCESSING`/`REFUND_PROCESSING`으로 두었다가 결과를 받아 확정하거나 되돌린다. 요청이 payment에 닿지 않은 경우는 order가 5분 뒤부터 같은 요청 ID로 다시 보낸다 (V132). 이전 결정(2026-12-14)은 두 경로 모두 제거였다
- [ ] D10 보증금(2026-12-14 일부 결정): 원장 `reference_id`를 보증금 ID로 바꾸고 `AuctionDeposit`의 원장 ID 컬럼을 없앤다. **정책 보류**: 낙찰된 보증금을 낙찰가에서 빼는지 돌려주는지(auction 동작 확인 후 설명)
- [x] D11 배분의 연결(2026-12-14): `OrderPaymentAllocation`·`PaymentRefundAllocation`이 지갑 원장·카드 결제를 가리키는 연결은 유지한다. 혼합 결제 환불이 "이 배분이 어느 거래였나"를 찾아가야 해서 역참조 규칙의 예외로 둔다
- [x] D12 확인: 프론트(`beadv5_2_TodayLunchMenu_FE`)는 에스크로 이력 API를 쓰고(정산 페이지 거래 내역 서랍), `PendingSellerIncome.updatedAt`은 화면에 쓰지 않는다(2026-12-14). `bid-fees` API는 백엔드·프론트 어디에서도 부르지 않아 삭제했다(2026-12-30, T2)
- [x] D13 에스크로 묶음(2026-12-14): 하나로 시작한다. D1로 구매확정도 받은 항목 단위가 되어, 풀기·환불 모두 "주문의 항목별 에스크로 목록"을 다룬다
- [ ] D14 **확인 필요**: 운영 DB에 쓰지 않는 enum 값(`CANCELLED`, `REQUESTED`/`FAILED`, `ORDER`) 데이터가 있는지. 마이그레이션의 "남아 있으면 중단" 검사로도 잡힌다

작은 기술 결정(2026-12-14). 코드 규칙과 사실로 정했다. 구현 중 이상하면 바꾼다.

- W2 `Wallet` 메서드 이름: `receiveRefund` → `refundOrder`, `receiveSettlement` → `depositSettlement`, `returnAuctionDeposit` → `refundAuctionDeposit`
- W3 `TimeProvider`, `IdentifierGenerator`는 domain에 둔다(도메인 객체가 직접 쓰고, 바깥으로 나가는 의존이 아님)
- C4·K5 Toss 승인 응답을 담는 값 객체 하나를 충전과 카드 결제가 함께 쓴다. 허용 결제수단 확인은 각자
- C6 `Charge.walletId` 삭제, 지갑은 회원 ID로 잠금 조회
- K7 카드 취소 기록의 `cancelScope`, `reason` 삭제(취소 금액과 `PaymentRefund.refundReason`으로 알 수 있음)
- O2 같은 주문의 결제 요청은 멱등: `OrderPayment`가 있으면 돈을 움직이지 않고 기존 결과를 돌려준다. 카드는 Toss 호출 전에 확인
- A1 건별 보증금 처리도 `AuctionDepositLedger`에 한 건만 넣어 처리한다(규칙 한 곳, 잠금 순서 통일). 묶음 실패 시 한 건씩 다시 처리하는 기능은 유지
- A7 반환할 보증금이 없거나 이미 반환됐으면 성공으로 끝내는 지금 동작은 멱등으로 보고 유지
- A8 "입찰 수수료(bid fee)" → "보증금" 이름 통일은 auction과의 이벤트 계약이라 payment 마지막에
- X3 FAILED outbox 이벤트는 관리자 API로 조회하고 PENDING으로 되돌려 재발행
- E4·S2 에스크로 `order_item_id` 유니크, 정산 지급 원장 `(reference_type, reference_id)` 부분 유니크 추가
- D3 후속: PENDING/PROCESSING 복구 잡은 5분 넘은 건을 1분마다 Toss 결제 조회로 마무리(값은 구현 때 조정)
- T5 후속: D2 적용 뒤 부하테스트로 지갑 락 경합 측정. 같은 입찰자가 여러 경매에 입찰하는 동안 주문 결제를 함께 보내고, 지갑 락 대기 시간·결제 응답 시간·묶음 처리량(PR #5 기준 700건/초)을 본다. 문제가 보이면 묶음 크기 축소, `jakarta.persistence.lock.timeout` 설정

정책 결정(보류). payment 흐름을 이해한 뒤 정한다.

- [ ] T10 반품 배송비: 공제 기준(반품 요청당/항목당/주문당), 남는 금액을 판매자에게 줄지
- [ ] D10 낙찰된 보증금의 끝(낙찰가 차감 / 반환)
- [ ] 소수 금액 방침(0단계 항목과 같음)

### 1-1-1. 목표 객체 모델 (2026-12-14)

payment가 하는 행동은 7가지다: 지갑 만들기, 충전, 주문 결제(지갑/카드), 구매확정 → 판매자 정산, 환불(구매자 취소/판매자 반품), 출금, 경매 보증금. 객체는 이 행동에 필요한 만큼만 둔다.

| 행동 | 맡을 객체 | 상태 |
|---|---|---|
| 지갑 만들기, 잔액 변경 | `Wallet`, `WalletTransaction` | 있음 (이름 변경, 잠금) |
| 충전 | `Charge`, `TossApproval`(새 값 객체, 카드와 공유) | 고침 |
| 주문 결제 | `OrderPayment`(결제 영수증, 수단 줄 묶음을 가진 애그리거트), `OrderPaymentAllocation`, `PaymentLines`(새로) | 크게 바뀜, 설계안 `PAYMENT-DESIGN.md` |
| 카드 결제·취소 | `CardPayment`(Toss 결제 한 건), `CardCancel`(취소 한 건) | 크게 바뀜, 설계안 `PAYMENT-DESIGN.md` |
| 구매확정·환불의 판매자 몫 | `Escrow`, `OrderEscrows`(새 묶음) | 설계 끝남 |
| 환불 | `PaymentRefund`, `PaymentRefundItem`, `PaymentRefundAllocation`, 반품 배송비 정책(새로) | 고침 |
| 출금 | `WithdrawRequest`, `WithdrawPolicy`, `BankAccount` | 끝남 |
| 경매 보증금 | `AuctionDeposit`, `AuctionDepositLedger` | 고침 |
| 정산 지급 | 정산 지급 Service(새로) | 새로 |
| 공통 | `Money`, `OutboxEvent`, Port | 정리 |

없어지는 것: `EscrowTransaction`, 항목별로 쪼갠 `CardTransaction` 행 구조, 쓰지 않는 enum 값.

### 1-2. 도메인별 작업 (안쪽부터. 도메인 하나에 PR 하나)

- [~] **출금 후속** — PR #20으로 출금 구조 정리 완료(2026-12-18). 남은 것:
  - [ ] **보안**: `WithdrawCryptoProperties`가 키가 비어 있으면 코드에 박힌 `local-dev-payment-withdraw-secret-key`로 대체한다. 배포에서 `PAYMENT_WITHDRAW_CRYPTO_SECRET_KEY`가 빈 값이면 공개된 키로 계좌를 암호화하므로, 기본값을 없애고 빈 값이면 기동에 실패하게 한다
  - [ ] 암호화 키가 하나뿐이고 버전이 없어, 키를 바꾸면 기존 계좌를 복호화할 수 없다. 키 교체 방식 결정 필요
  - [ ] 관리자가 처리 대기(`PROCESSING`) 출금 요청을 목록으로 볼 API가 없다(id를 알아야 처리 가능). 복수 완료·실패 처리는 건별 송금 흐름이라 보류
  - [ ] 남은 Javadoc 정리: `BankAccount`, `WithdrawCommand`, `ProtectedBankAccount`, `WithdrawAccountProtectionAdapter`
- [ ] **지갑 (W1~W4)**: 잠금 통일, `receive`/`return` 메서드 이름, 바깥 의존 인터페이스를 `application/port`로, 중첩 타입 최상위로. 확인(2026-12-18): `receiveRefund`·`receiveSettlement`·`returnAuctionDeposit` 이름 그대로, 잠금 없는 지갑 조회가 `OrderPaymentService`(2곳)·`PaymentRefundService`·`ConfirmChargeService`(`findByWalletId`)에 남아 있음(T5)
- [~] **에스크로 (E1~E9)** — PR #12로 E2~E7 완료. 남은 것: E1·T6 풀기 잠금(P11, P12), E8 consumer javadoc(D1과 함께), E9 리스너 DLQ. 아래 '에스크로 설계' 그대로. 추가로 판매자 에스크로 묶음(풀기)·주문 에스크로 묶음(환불 배분), 풀기 잠금, `order_item_id` 유니크, 리스너 DLQ. 팩토리·`ORDER` 삭제 시 `EscrowTest`, `OrderPaymentServiceTest`, `PaymentSearchServiceTest`도 고친다
- [~] **충전 (C1~C8)** — 2026-12-20 Service 판단을 도메인으로 일부 이동(8e319a0a). 완료: `Charge.validateConfirmable`·`create` 금액 검증·`fail` 기본 사유·`failAtRedirect(code, message, at)`, `TossPaymentConfirmation`(`validateChargeConfirmation`, `resolveBankCode`)으로 승인 응답 대조 이동(C1, C4 일부), Command 3개(`ChargeCreateCommand`·`ChargeConfirmCommand`·`ChargeConfirmFailureCommand`)가 필수값 검증을 compact constructor로 가짐, `ConfirmChargeService`가 Toss 승인 호출을 트랜잭션 밖으로 빼고(조회·검증 → PG 호출 → 승인 반영, 거절 시 `CONFIRM_FAILED` 별도 기록) `ChargeFailureRecorder`(`REQUIRES_NEW`)와 Service 합성을 없앰(충전 쪽 P7, 2026-12-30). 알려진 위험: 충전·지갑 조회에 잠금이 없어 같은 충전을 동시에 확정하면 Toss는 승인됐는데 충전이 `CONFIRM_FAILED`로 남을 수 있다(C6 잠금 조회로 해결). 남은 것(2026-12-21 확인): `Charge`에 `cancel()`·`CANCELLED`·`isSuccess()`·`BigDecimal`(`requestedAmount`, `approvedAmount`)·`walletId`가 그대로 있다. `Money` 전환, `walletId` 삭제와 회원 ID 잠금 조회(C6), 미사용 `cancel()`·`CANCELLED`·`isSuccess()` 삭제, 승인 값 객체를 카드와 공유(C4·K5), pgOrderId 규칙을 `Charge.create`로(C3 확인 필요)
- [~] **카드 (K1~K7)** — PR #13~#16으로 일부 진행(위 완료 목록). 2026-12-20(5a63bfa1) `CardPaymentConfirmService`에 남은 판단을 도메인으로 이동: `CardFailureReason`(실패 사유 기본값), `PgPaymentRecord.createIfResponded`, `CardPaymentGroup.isSupersededBy`, `CardPaymentConfirmCommand.restore`. 남은 항목은 아래 K1~K7을 코드와 대조해 확인한다. 결과 이벤트 outbox, 중복 결제 확인, 카드 결제를 PG 결제 한 건 단위로 바꾸고 남은 취소 가능 금액을 맡게 함(D7), 승인 응답 대조를 도메인으로, 취소 행을 SUCCESS로 바로 생성, 안 쓰는 필드·enum 정리
- [~] **주문 결제 (O1~O8)** — 검증 통합은 PR #17의 `OrderPaymentLines`로 일부 진행. `OrderPayment` 애그리거트화(배분 합계·남은 환불 가능 금액·구매자 확인 일부는 `validateBuyer` 등으로 있음)는 확인 필요. 결제 항목 묶음(`PaymentLines` 가칭)으로 검증 3곳 통합, 중복 판단을 `OrderPayment` 존재로, 결제·통지 한 트랜잭션, 실패 코드 매핑, `OrderPayment`가 배분 묶음을 가진 애그리거트가 되어 배분 합계 검사·수단별 남은 환불 가능 금액·환불 배분 계획·구매자 확인을 맡음, 안 쓰는 상태 삭제, `Money`
- [~] **환불 (R1~R8)** — PR #13·#16·#17로 일부 진행: 카드 환불 판단은 `OrderCardPayments`가 맡음, 환불 요청 검증은 `PaymentRefundCommand`/`SellerRefundCommand`로, 환불 상태 검사는 `PaymentRefund`로 이동. **D5와 달라진 점**: 혼합 결제 환불(`MIXED`)을 없애고 카드와 지갑이 섞인 환불은 예외로 거절한다(PR #13). 남은 것: `PaymentRefundService`가 588줄로 getter 판단이 남아 있음, 환불 계획을 `OrderPayment`가 맡는 구조는 아직 아님. 원래 계획: 환불 수단과 금액 배분을 `OrderPayment`의 환불 계획에서(카드 먼저, 항목 기준 MIXED 판단과 카드 거래 개수 추측 제거), `PaymentRefund.create`가 총액·사유 검사, 상태 정리(D8), 판매자 반품은 잠금 뒤 계산·배송비 정책 객체, 수단별 실행 분리, 통지 정리(D9), `now()` 한 번, 안 쓰는 저장소 메서드 삭제
- [ ] **경매 보증금 (A1~A8)**: 같은 규칙 세 벌을 `AuctionDepositLedger` 하나로, 반환을 한 행동으로, 원장 참조(D10), `Money`, 낙찰 보증금 끝 상태, consumer의 트랜잭션·재시도를 Service로, 호출자 없는 `bid-fees` API, "수수료"·"보증금" 이름 통일
- [ ] **정산 지급 (S1~S3)**: consumer 로직을 Service로, 원장 부분 유니크, 정산 유형 매핑을 enum으로
- [ ] **발행·정리 (X1~X6)**: outbox 경로를 `PaymentEventPort`로 통일, `OutboxEvent` ID·시각 주입, FAILED 재처리, 이벤트 검증 예외, 컨트롤러 역할 판단을 `RoleGuard`로, 안 쓰는 저장소 메서드·토픽 상수

### 에스크로 설계 (2026-12-11 결정)

**정의**: 주문 항목 하나에 대해, 구매자가 낸 돈 중 판매자 몫을 구매확정까지 묶어 두고, 판매자에게 넘길지(풀림) 구매자에게 돌려줄지(환불)를 정하는 객체. 실제 돈을 담지 않는 약속의 장부이고, 판매자 지갑 입금은 settlement가 맡는다.

**필요한 이유**: 구매확정 전 판매자에게 돈이 가지 않게 하는 구매자 보호, 환불 재원의 한도, 여러 판매자 주문을 항목별 판매자 몫으로 나누기, 정산의 출발점.

**상태와 전이**

```
HELD ──(부분 환불 0회 이상)──→ RELEASED (구매확정. 7일 자동 확정은 지금 이벤트가 오지 않음, T4)
                          └─→ REFUNDED (남은 금액 0)
```

- 환불은 `HELD`에서만 된다. 풀린 뒤에는 판매자 몫이다. order도 구매확정(`COMPLETED`) 뒤에는 취소·반품을 막는다
- 지금 `Escrow.applyRefundAmount`는 `RELEASED`에서도 환불을 허용하고 `PaymentRefundService`는 `isHeld`만 고른다. 엔티티 규칙을 `HELD` 전용으로 맞춘다
- 풀림 → 판매자 입금은 지금처럼 settlement를 거친다(정산 후보 이벤트 → 정산 → 지급 요청 → `Wallet.receiveSettlement`)

**필드**

| 남김 | 이유 |
|---|---|
| `id` | 식별자 |
| `order_id` | 구매확정·환불이 주문 단위로 오고, 같은 주문의 결제 중복 방지·주문 단위 잠금에 쓴다 |
| `order_item_id` | 보관 단위. 지금의 `reference_id` + `reference_type`을 대신한다 |
| `seller_member_id` | 구매확정은 주문+판매자 단위로 온다. 정산 후보 이벤트 수신자, 판매자 반품 환불 확인, 정산 대기 목록·탈퇴 검사 |
| `original_amount` | 처음 보관한 금액 |
| `amount` | 남은 금액. 풀릴 때 판매자 몫. `0 ≤ amount ≤ original_amount` |
| `status`, `created_at`, `released_at` | 상태와 시각. `released_at`은 정산 후보 이벤트에 담긴다 |

| 뺌 | 이유 |
|---|---|
| `reference_type` (`ORDER`) | V22 이전 데이터용. 새로 만드는 것은 모두 `ORDER_ITEM`이고, `ORDER`는 이미 환불 대상에서 빠진다 |
| `buyer_member_id` | 에스크로 역할이 아니다. 돌려줄 대상·수단은 결제(`OrderPayment`, `OrderPaymentAllocation`)가 알고, 주문 주인 확인은 order가 한다. 판매자 반품 환불에서 구매자를 얻는 곳(`PaymentRefundService:199-202`)은 `OrderPayment` 조회로, 구매자 확인(`:541`)은 `OrderPayment` 비교나 삭제로 바꾼다 |
| `refunded_amount` | 읽는 곳이 없다. 원금 − 남은 금액으로 계산된다 |
| `refunded_at`, `updated_at` | 환불 시각은 `PaymentRefund`에 있다. `updated_at`은 조회 응답에만 쓰인다 |

**행동**: `Escrow.hold(...)`(생성, 팩토리 6개를 하나로), `release(now)`, `refund(Money)`(`HELD`에서만, 남은 금액 이하, 0이 되면 `REFUNDED`). 판매자 한 명의 에스크로 묶음을 푸는 판단(`EscrowReleaseService`의 상태 분기·합계·결과 상태)은 일급 컬렉션 후보.

**풀기 단위(D1)**: 구매확정 이벤트가 확정된 주문 항목 ID 목록을 담으므로, 판매자 단위로 HELD를 전부 푸는 지금 방식(`findAllByOrderIdAndSellerMemberId`)을 받은 항목만 푸는 방식으로 바꾼다. 위 판매자 에스크로 묶음은 '받은 항목들의 에스크로 묶음'이 된다.

**미결정**

- [x] `EscrowTransaction` 제거로 결정(2026-12-13): 금액이 바뀌는 출처가 환불 하나뿐이고 그 이력은 `PaymentRefundItem`에 있어 중복 기록이다. 금액이 바뀌는 출처가 둘 이상이 되거나 감사 이력 요구가 생기면 `Escrow` 행동이 기록을 돌려주는 형태로 다시 도입한다(지금 카드 결제는 HOLD 기록이 빠져 있어 두 곳이 어긋난 사례)
  - [x] 판매자 이력 API(`GET /seller/orders/{orderId}/escrow-transactions`): 프론트가 쓰므로 유지하고, `EscrowEvents`가 에스크로 한 행에서 사건을 구성한다. 줄 목록 대신 에스크로를 그대로 돌려주려면 프론트의 거래 내역 서랍을 바꿔야 한다(별도 PR)
  - [x] 이력은 `PaymentRefundItem`이 아니라 에스크로(`created_at`, `refunded_at`, `released_at`)로 구성한다. 부분 환불이 없어져 환불 건별 이력이 필요 없다
  - [x] 테이블 삭제는 V112로 했다. db-migration과 payment를 함께 배포한다
- [x] 반품 왕복 배송비 6,000원: 공제를 삭제했다(T10, PR #12). 배송비 정책이 다시 필요하면 에스크로가 아니라 환불 쪽 정책 객체로 다룬다. 반품된 항목이 구매확정으로 풀리는 문제는 T4에 남아 있다

**마이그레이션**: `ORDER` 참조 데이터가 남아 있으면 중단하는 검사를 먼저 두고, 컬럼 삭제는 db-migration과 payment를 함께 배포한다. settlement 이벤트 계약(`amount`, `releasedAt`)은 바뀌지 않는다.

### PG 호출과 트랜잭션 설계 (2026-12-13 결정, D3)

PG(Toss) 승인·취소는 DB 트랜잭션 안에서 부르지 않는다. 트랜잭션이 없는 Service가 세 단계를 차례로 부른다.

```
① 트랜잭션 1: 의도 커밋   충전·카드 결제·환불을 PENDING/PROCESSING으로 저장, 검증, 에스크로 예약(환불)
② 트랜잭션 없이 PG 호출   DB 락을 잡지 않은 상태
③ 트랜잭션 2: 결과 커밋   성공 → 승인 + 지갑 입금 등 / 실패 → FAILED 기록 + 예약 되돌리기
```

- 최종 결과(지갑 입금 등)를 PG 전에 커밋하지 않는다. PG가 실패하면 없는 돈이 생긴다.
- `@TransactionalEventListener(AFTER_COMMIT)`은 알림·이벤트 발행에 쓴다(outbox 발행이 이미 이 방식, 카드 결과 이벤트도 outbox로 옮긴다, P8). PG 승인은 그 결과로 응답하고 ③을 해야 하므로 이벤트 리스너에 넣지 않고 Service가 순서대로 부른다.
- 해결되는 것: 실패 기록 롤백(P7, ③이 별도 트랜잭션), 트랜잭션 안 외부 호출, 커밋되지 않던 PENDING·PROCESSING 상태(D8).
- PG는 승인했는데 ③이 실패하면 PG 취소로 보상한다.
- 서버가 ②와 ③ 사이에 죽어 PENDING/PROCESSING이 오래 남으면, 복구 잡이 Toss 결제 조회로 실제 결과를 확인해 ③을 마무리한다. 이 복구 잡은 새로 만든다.
- 환불(카드 취소)도 같다: ① 에스크로 차감 + 환불 PROCESSING 커밋 → ② Toss 취소 → ③ SUCCEEDED + 지갑 입금(지갑 배분분) 커밋, 실패 시 FAILED + 에스크로 차감 되돌리기. 이렇게 하면 환불 부분 커밋(P2)도 구조적으로 사라진다.

### 결제 수단과 환불 설계 (2026-12-13 결정)

- **혼합 결제 유지**: 주문 하나를 금액으로 나눠 낸다(예: 5만 원 = 지갑 3만 + 카드 2만). 항목마다 수단을 정하는 방식이 아니다. 결제 API는 나중에 만들고, 이번 리팩터링은 구조만 혼합 결제가 들어갈 수 있게 바꾼다.
- **돈이 어디서 왔나(결제 수단)와 누구 몫인가(에스크로)를 나눈다**: 에스크로는 지금처럼 주문 항목별 판매자 몫이고 결제 수단을 모른다. 수단은 `OrderPayment`의 배분이 안다.
- **`OrderPayment`가 배분 묶음을 가진 애그리거트**: 생성 시 배분 합계 = 총액, 수단별 남은 환불 가능 금액을 안다. 그래서 `OrderPaymentAllocation`, `PaymentRefundAllocation`, `PaymentAllocationMethod`, `MIXED` 값은 삭제하지 않고 역할을 준다. `OrderPaymentMethod`/`PaymentRefundMethod`의 `MIXED`를 저장할지 배분에서 계산할지는 구현 때 정한다.
- **환불 배분 규칙: 카드 먼저(2026-12-14 변경).** 환불 금액을 카드 배분의 남은 금액까지 카드로 취소하고, 나머지를 지갑으로 돌려준다. 구매자의 카드 청구가 먼저 사라진다. 각 수단은 자기가 낸 금액까지만 돌려받으므로 카드로 낸 돈이 지갑 예치금으로 바뀌지 않는다. 예: 지갑 3만 + 카드 2만 주문에서 22,000 환불 → 카드 20,000 + 지갑 2,000. 반품 배송비는 나누기 전에 뺀다.
- **저장 모양**: 수단별 금액은 `order_payment`의 컬럼이 아니라 `order_payment_allocation`에 수단마다 한 줄(금액, 남은 환불 가능 금액, 지갑 원장 ID 또는 카드 결제 ID)로 둔다. 수단이 늘어도 컬럼을 늘리지 않는다. 환불은 `OrderPayment`에 배분 계획을 받아 지갑 입금·카드 취소를 실행하고 결과를 `PaymentRefundAllocation`에 남긴다. 지금의 항목 기준 MIXED 판단(`PaymentRefundService:351-372, 576-624`)은 이 방식과 맞지 않아 없앤다.
- **카드 결제 단위**: 카드 부분은 주문의 일부 금액에 대한 PG 결제 한 건이다. 지금처럼 주문 항목마다 카드 거래 행을 쪼개는 구조는 맞지 않는다. 취소도 항목이 아니라 금액 단위다(D7).

## 2단계: settlement

### 2-1. 정한 것 (2026-12-18)

월 정산과 부분 정산은 만드는 방식(item을 묶어 `Settlement` 생성), 수수료(item 등록 때 확정), 지급 경로가 같고 다른 것은 트리거와 묶는 범위뿐이라 하나로 합친다.

- [x] 정산은 한 종류다. `SettlementType`(`MONTHLY`/`PARTIAL`)과 `settlement.settlement_type` 컬럼을 삭제한다(과거 구분 정보는 버린다)
- [x] 정산은 판매자가 요청한다. 월 집계 배치(`MonthlySettlementAggregationScheduler`)와 월 일괄 지급(`requestMonthlyPayouts`)을 없앤다
- [x] 요청 방식은 두 가지다: 정산할 item을 골라서, 또는 정산 가능한 item 전체를 한 번에
- [x] 정산하지 않은 `SettlementItem`은 무기한 보관한다(자동 정산·소멸 없음)
- [x] 수수료는 지금처럼 item 등록 때 한 번만 계산한다(settlement). payment는 받은 `payoutAmount`를 그대로 입금한다. 출금 수수료(1,000원, payment)는 별개다
- [x] 실패 재시도 스케줄러(`RetryableFailedPayoutScheduler`)는 유지한다. 배치 트리거가 아니라 실패 복구이고, 연월·유형 조건 없이 재시도 가능한 FAILED 전체를 대상으로 바꾼다
- [x] 같은 item의 동시 정산 요청은 item 비관적 락(`FOR UPDATE`)으로 막는다. 지금 부분 정산 생성은 item을 잠금 없이 읽고 `isAlreadyAggregated`로 검사해서, 두 요청이 동시에 통과하면 정산 둘이 생겨 이중 지급된다(월 집계는 조건부 UPDATE로 막았지만 부분 정산은 아님). 판매자 요청이 유일한 입구가 되므로 이 경로를 막는다
- [x] 전체 정산은 별도 엔드포인트로 만든다(item을 고르는 기존 POST와 분리)
- [x] `SettlementStatus.PENDING`을 없앤다. 정산은 `PROCESSING`으로 생성되고, 재시도는 `FAILED → PROCESSING`으로 바로 간다(생성·재시도 직후 바로 바뀌는 상태였다). 탈퇴 검사(member `MemberWithdrawalCheckFeignAdapter`)는 처리 중(`PROCESSING`) + 실패(`FAILED`) 정산 + 정산 안 한 item 세 가지로 막는다. 지금은 `FAILED` 정산이 있어도 탈퇴할 수 있다. 계약(`SettlementSellerWithdrawalSummaryResponse`)은 settlement가 `hasFailedSettlement`를 추가하고 `hasPendingSettlement`는 `false`로 유지 → member가 새 필드를 보게 배포 → `hasPendingSettlement` 삭제 순서로 바꾼다

- [x] 지급 요청 방식(2026-12-18): settlement → payment 지급 요청을 Kafka 이벤트 쌍(요청·결과)에서 Feign으로 바꾼다. `CLAUDE.md` 규칙(응답 결과에 따라 다음 로직이 달라지면 Feign)에 맞고, 월 일괄 지급이 없어져 Kafka를 쓸 대량 처리 이유가 사라졌다. 판매자 응답에서 입금 결과를 바로 알고, 지급 요청·결과 outbox와 결과 consumer·DLQ가 없어지며, 결과가 오지 않으면 `PROCESSING`에 영원히 남던 문제도 해결된다. 구조는 PG 호출(D3)과 같다: ① 트랜잭션 1에서 정산을 `PROCESSING`으로 만들어 커밋 → ② 트랜잭션 없이 payment 내부 API(`/internal/payments/...`)를 Feign 호출 → ③ 트랜잭션 2에서 `COMPLETED`/`FAILED`. payment 지급은 `settlementId`로 멱등하므로 응답을 못 받았을 때나 `PROCESSING`이 오래 남았을 때 같은 호출을 다시 보내는 것이 안전하다(재시도 스케줄러가 맡는다). settlement에 openfeign 의존성과 `@EnableFeignClients`가 필요하다. 정산 후보 이벤트(payment → settlement, 단순 통지)는 Kafka 그대로다. 정해야 할 것: Feign 타임아웃, payment 다운 시 `FAILED` 처리와 재시도 사유 분류
- [x] 범위: 정산 단일화와 정산 상태 판단 이동(지급 결과·재시도 판단을 `Settlement`로)을 한 PR로 한다. `settlement_year`·`settlement_month` 컬럼은 일단 유지하고 요청 시각에서 채운다(조회 필터와 프론트 영향 확인 전까지, 정리는 후속). settlement 금액을 `Money`(BIGINT)로 바꾸는 것도 이번에 함께 한다. 서비스 사이 메시지·DTO의 금액은 숫자 타입(`BigDecimal`)으로 두고 경계에서 변환한다

코드로 확인한 사실(2026-12-18):
- `Settlement.deduct`, `SettlementItem.applyRefund`·`isDepleted`·`markUnassigned`는 호출처가 없다(에스크로 환불은 `HELD`에서만 되므로 정산 후 환불이 없다). `markProcessing`은 테스트에서만 쓴다. 삭제한다
- 수수료는 `registerSettlementItem`(item 등록)에서 한 번 계산하고 월·부분 정산 모두 item의 합계만 쓴다
- `SettlementOpsController`(`/api/settlements/failed-payout/*`)는 `authenticatedMember`를 받고도 권한 검사를 하지 않는다. 게이트웨이에서 막는지 확인 필요(범위 밖, 별도로 다룬다)

### 2-2. 작업 (2026-12-18 구현, PR #21 머지)

- [x] 도메인: `Settlement.create(id, sellerId, SettlementItems, now)` 하나로 합치고 `PROCESSING`으로 생성. `SettlementItems`(일급 컬렉션)가 요청 가능 여부·합계·연결을, `Settlement`이 완료·실패·재시도 가능 여부를 맡는다. `SettlementFeePolicy`(수수료 10% 버림)와 `SettlementItem.create`로 수수료 계산 이동. 호출처 없던 `deduct`·`applyRefund`·`isDepleted` 등 삭제
- [x] 월 집계 배치·`SettlementType`·`PENDING`·월 정산 인덱스(V39) 삭제(V125). 시드의 `PENDING` 정산은 정산 가능 item으로 바꿈
- [x] 판매자 요청: `GET /api/settlements/seller/requestable-items`, `POST /requests`(항목 선택), `POST /requests/all`(전체). 정산 항목 비관적 락으로 같은 항목의 동시 요청을 막는다(락을 빼면 통합 테스트가 실패하는 것을 확인)
- [x] 지급을 payment 내부 API(`POST /internal/payments/settlement-payouts`) Feign 호출로 변경: 정산 생성 커밋 → Feign → 결과 커밋. 실패하면 `FAILED`와 사유, 재시도 스케줄러(10분)가 재시도 가능한 `FAILED`와 5분 넘게 `PROCESSING`인 정산을 다시 지급(payment가 `settlementId`로 멱등). 실제 payment를 띄워 정산 `COMPLETED`·지갑 입금·원장 유형 `SETTLEMENT`까지 확인
- [x] 지급 요청·결과 outbox(`OutboxEvent` 등)와 결과 consumer·DLQ replay 운영 API(`/failed-payout/replay`) 삭제. 수동 재지급(`/failed-payout/manual-retry`)은 유지, 불가하면 409 예외
- [x] 탈퇴 검사: 요약 응답에 `hasFailedSettlement` 추가(member가 `FAILED` 정산이 있으면 거절). `hasPendingSettlement`는 항상 `false`로 유지
- [x] payment: 원장 유형 `SETTLEMENT` 추가, 중복 지급 판정은 `SETTLEMENT`·`MONTHLY_SETTLEMENT`·`PARTIAL_SETTLEMENT` 모두, `Wallet.receiveSettlement` → `depositSettlement`
- [x] 프론트(`beadv5_2_TodayLunchMenu_FE`): API 경로·응답(`settlementType` 제거), 월 정산 필터 제거, 지갑 내역에 `SETTLEMENT` 라벨. 커밋하지 않았다(그 저장소에 이 작업과 무관한 수정이 있음)

배포 순서: payment, db-migration V125~V128, settlement, member를 함께 배포한다(다른 환경이 없어 단계 배포를 하지 않았다). V125는 `PENDING` 정산이나 `PROCESSING` 항목이 남아 있으면 중단한다. settlement 배포 환경에 `SERVICES_PAYMENT_URL`이 있어야 기동한다(`.env-local`에는 있음).

남은 것(후속):
- [x] settlement 금액을 `Money`(BIGINT)로 전환(V126, 2026-12-19): 도메인 `Money`·`MoneyConverter`, 정산 후보 이벤트의 `grossAmount`는 consumer에서 원 단위 정수로 바꾸고 소수면 검증 실패로 DLQ, payment 호출은 `Money.amount()` 그대로, 결과·응답 DTO는 `long`. 정산 가능 항목 조회의 금액 비교 조건은 뺐다(생성 시점에 0 초과만 허용). V126은 소수 금액이 남아 있으면 중단
- [x] 옛 Kafka 지급 경로·유형별 원장 유형 정리(2026-12-19, 다른 환경이 없어 같은 PR에서 함): payment의 지급 요청 consumer·요청 메시지·`SettlementPayoutCommand`·요청 DLQ 삭제, 원장 유형 `MONTHLY_SETTLEMENT`·`PARTIAL_SETTLEMENT` 삭제(V127이 기존 행을 `SETTLEMENT`로 변경), 안 쓰는 settlement 테이블 `outbox_events`·`settlement_refund_manual_action` 삭제(V128), settlement·payment README 갱신
- [x] 판매자 알림: 새 입금 API가 알림용 `SELLER_SETTLEMENT_PAYOUT_RESULT`를 발행하지 않아 notification의 정산 지급 알림이 끊겨 있었다. 입금이 실제로 일어났을 때만 같은 트랜잭션 outbox로 발행하도록 복구(재요청에는 발행 안 함)
- [ ] 지급 실패 알림: 지금도 성공 알림만 있다(이전에도 실패 알림 경로는 사실상 없었다). 실패를 판매자에게 알릴지 정책 결정 필요
- [ ] 알림 이벤트 계약 정리: `SellerSettlementPayoutResultMessage`의 `requestEventId`는 이제 항상 null이고 `failureReason`은 항상 null이다. payment·notification 양쪽 계약을 함께 정리
- [ ] 계약 정리: member의 `hasPendingSettlement` 검사와 settlement 응답의 `hasPendingSettlement`·`hasPartialSettlementAvailable` 이름 정리
- [ ] 문서: 옛 흐름을 설명하는 `settlement/docs/부분 정산 구현 가이드.md`, `settlement/docs/정산_운영_가이드.md`, `payment/docs/부분 정산 연동 가이드.md`, `payment/docs/결제_정산환불_흐름_가이드.md`의 정산 부분을 갱신하거나 삭제
- [ ] 프론트 화면: 탭 이름 '월 정산 내역'·'부분 정산 가능'을 단일 정산 용어로, 전체 정산 버튼(지금은 '모두 선택 후 요청'으로 가능)
- [ ] `SettlementOpsController`(`/api/settlements/failed-payout/manual-retry`)는 `authenticatedMember`를 받고도 권한 검사를 하지 않는다. 게이트웨이 차단 여부 확인
- [ ] `settlement_year`·`settlement_month` 컬럼 정리(요청 시각과 중복)
- [x] payment 원장 `(reference_type, reference_id)` 부분 유니크(S2): V129로 추가(2026-12-19, 위 '정산 입금 동시성 보강' 기록). 운영 DB는 배포 전 중복 `SETTLEMENT` 원장 조회가 필요하다
- [ ] 정산 입금 멱등 요청 검증: payment `SettlementPayoutService.deposit`은 같은 `settlementId`가 오면 금액이 달라도 조용히 성공 처리한다(중복 판단이 `settlementId`만 본다). 같은 요청일 때만 같은 결과를 주려면 기존 원장의 금액과 비교해 다르면 거절해야 한다. 지금은 settlement가 같은 정산의 금액을 바꿔 보내지 않아 문제가 없지만, 버그가 생겨도 알아채지 못한다. 기존 원장을 `Wallet`에 넘겨 비교하는 구조라 범위가 커서 후속으로 둔다
- [ ] 정산 입금의 지갑 생성 위치: `deposit`이 `Wallet.create`로 객체를 매번 만든 뒤 `createIfAbsent`(`INSERT ... ON CONFLICT DO NOTHING`)를 부른다. 가입 이벤트 유실 대비(커밋 `0e3005f0`)라 유지하기로 했다(2026-12-19). 호출처(정산 입금, 충전, 가입 이벤트)가 같은 두 줄을 쓰므로, 지갑이 있으면 `SELECT FOR UPDATE`만 하고 없을 때만 생성하는 `Supplier<Wallet>` 방식으로 합칠지는 지갑(W1~W4) 정리 때 정한다

## 3단계: order

- [ ] `OrderCancelService`, `ReturnInspectService`, `OrderConfirmService`: 상태 판단·소유자 확인을 엔티티로 (payment 환불 정리 이후)
- [ ] payment T4의 order 쪽 원인: `OrderAutoConfirmScheduler`가 구매확정 이벤트를 보내지 않음, `OrderConfirmService`가 반품 중 항목이 있어도 판매자별 이벤트를 보냄. D1대로 자동 확정도 `AUTO` 이벤트를 보내고, 이벤트에 확정된 주문 항목 ID 목록을 담는다 (돈 문제라 3단계를 기다리지 않는다)
- [x] payment T2에 맞춰 order `PaymentClient`의 Feign 경로를 `/internal/payments`로 변경 — PR #23

## 4단계: auction, product

- [ ] auction: consumer 4개의 로직을 Service로, `AuctionSchedulerService` 마감 판단(`isClosableAt`)·낙찰가 수수료 계산을 도메인으로
- [ ] product: consumer 3개의 로직을 Service로, 상태 판단 정리

## 5단계: member

- [ ] 이메일·계좌 인증의 시도 횟수·만료 판단, 회원 상태 판단을 엔티티로 (`Member.isActive()` 재사용). 돈과 무관하고 독립적이라 다른 단계 사이에 끼워 넣어도 된다

## 6단계: notification, ai, cart

- [ ] `NotificationService`(618줄): 알림 문구 조립 분리 중심
- [ ] ai, cart: 남은 위반 정리

## 마지막: 서비스 사이 금액 타입

- [ ] 각 모듈에 금액 값 객체가 들어간 뒤 Kafka·Feign 계약의 금액을 정수로 맞춘다. 받는 쪽이 두 형식을 모두 받게 먼저 배포하고, 그다음 보내는 쪽을 바꾼다

## 진행 중 알게 된 것 (계속 추가)

- 코드를 쓰기 전에 `.claude/rules/java-oop.md`와 `method-naming.md`를 먼저 읽는다. 새 `of`/`from`, `toMoney` 같은 변환 메서드, `entries`·`item` 같은 모호한 변수명, 금액의 `BigDecimal`을 만들지 않는다 (PR #12에서 반복 지적).
- 단위 하나를 끝낼 때마다 변경을 보여 주고 사용자 확인을 받은 뒤 커밋한다.
- 서비스 호출부에서 `validateX` 다음에 `changeX`를 잇지 않는다. 검사는 변경하는 도메인 메서드 안에 둔다 (`OrderEscrows.refund`).
- 마이그레이션이 컬럼을 지우면 개발 시드(`db/seed/dev_seed_*.sql`)도 같이 고친다.

- 예외 타입을 바꾸면 그 예외를 `catch`해 결과 코드를 정하는 곳을 함께 고친다 (`OrderPaymentService.payOrder` 사례).
- 상태를 없애거나 컬럼을 지우는 마이그레이션은 "남은 데이터가 있으면 중단"하는 검사를 먼저 두고, db-migration과 서비스를 함께 배포한다.
- 서비스 사이 계약(API 경로, 이벤트 형식)을 바꿀 때는 서비스가 따로 배포되므로 받는 쪽이 옛 형식과 새 형식을 모두 받게 먼저 배포하고, 보내는 쪽을 바꾼 뒤, 옛 형식을 지운다.
- 사실을 가진 서비스가 그 사실을 이벤트로 알린다. 다른 서비스의 규칙(예: order의 7일 자동 확정)을 받는 쪽에서 다시 계산하지 않는다.
