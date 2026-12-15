---
paths:
  - "**/src/main/java/**/*.java"
---

# Java 코드의 OOP 규칙

오브젝트(조영호) 기반. 핵심은 **Tell, Don't Ask**: 판단과 규칙은 도메인 객체가 갖고, Service는 조회·트랜잭션·도메인 메서드 호출만 한다. 기존 코드 수정 전 스캔 절차와 설계 판단 방법은 `oop-principles` 스킬에 있다.

계층: `presentation → application → domain ← infrastructure` (각 모듈 `com.goods.{module}` 아래). application은 presentation과 infrastructure를 import하지 않는다. 바깥과의 연결은 아래 '의존성'의 Port로 뒤집는다.

## Service는 호출만 한다

- Service 메서드는 "조회 → 도메인 메서드 호출 → 저장/이벤트 발행"으로 읽혀야 한다. 비즈니스 판단(`if`로 상태·값 비교), 계산(금액·수수료·기간), 상태 전이 검사는 Service에 두지 않는다.
- getter로 꺼내 Service가 판단하지 않는다.
  ```java
  // 나쁨
  if (auction.getStatus() != AuctionStatus.ONGOING) return;
  if (auction.getEndedAt().isAfter(now)) return;
  // 좋음
  if (!auction.isClosableAt(now)) return;
  ```
- 판단 뒤에 상태 변경이 이어지면 둘을 한 도메인 메서드로 합친다. Service에 `canX()` 다음 `changeX()`를 잇지 않는다 — 도메인 메서드 안에서 검사하고 바꾼다.
- DB·외부 시스템을 봐야만 알 수 있는 사실(중복 여부, 다른 서비스 응답)은 Service가 조회해 **결과만** 도메인 메서드 인자로 넘긴다. 판단은 도메인이 한다.
- 행동이 없는 단순 조회·CRUD에는 억지로 적용하지 않는다. 응답 DTO 변환용 getter는 둔다.
- 원인 객체를 먼저 만들어 규칙을 검증한 뒤 돈·상태를 바꾼다. 예: `WithdrawRequest.create(...)`(최소 금액·수수료) → `wallet.withdraw(...)`. 규칙에 어긋난 요청은 지갑을 건드리기 전에 거절된다.
- "있는지"는 목록을 가져와 메모리에서 세지 말고 `exists` 조회로 판단한다. 페이지 크기로 잘린 목록으로 판단하면 범위 밖 데이터를 놓친다.
- Controller에는 판단을 두지 않는다. 여러 조회를 조합한 판단도 Service 메서드로 옮긴다.

## Service의 입력과 출력

변환 코드를 늘리지 않으면서 application이 presentation을 모르게 한다.

- 입력이 값 몇 개면 Service 메서드 인자로 받는다 (`cancel(UUID memberId, UUID orderItemId)`).
- 입력이 크면 record를 `application/dto`에 두고, Controller가 그 record를 `@Valid @RequestBody`로 **그대로** 받는다. Request → Command 변환 계층을 따로 만들지 않는다.
- 출력은 도메인 객체나 `application/dto`의 result record다. HTTP 응답 형태가 필요하면 Controller가 한 번 변환한다.
- presentation에 Request를 따로 두고 변환하는 건 HTTP로 받는 형태와 Service 입력이 실제로 달라질 때만이다 (Multipart, 같은 Service를 Kafka consumer도 다른 형태로 호출 등).
- 인증·헤더에서 오는 값(`memberId`)은 DTO에 넣지 않고 별도 인자로 넘긴다.

## 엔티티

- 생성은 정적 팩토리 `create(...)` + `protected` 기본 생성자. public 생성자와 setter(`@Setter` 포함)를 만들지 않는다.
- 상태 변경 메서드는 의도를 드러낸다 (`cancel()`, `changeShippingInfo(...)`). `setStatus` 금지.
- 컬렉션은 수정 불가능하게만 노출하고, 변경은 애그리거트 루트의 `addX`/`removeX`에서 규칙을 검증한 뒤 한다.
- 연쇄 접근(`order.getItems().get(0).getProduct()`) 대신 의도 메서드를 둔다.
- 규칙은 한 곳에만 둔다. 같은 판단이 이미 엔티티나 enum에 있으면 재사용한다 (`OrderItem.canCancel()`, `Product.validateSeller()`).
- 생성 직후 같은 트랜잭션에서 바로 바뀌는 상태를 두지 않는다. 처음 저장되는 상태로 만든다 (출금 요청은 `REQUESTED` 없이 `PROCESSING`으로 생성).
- 두 엔티티의 연결은 한 방향으로 둔다. 결과(원장, 이력)가 원인을 참조하고, 원인이 결과의 ID를 되받아 저장하지 않는다 (`wallet_transaction.reference_id` → 출금 요청).
- 형식 규칙이 있는 값(금액, 계좌번호 등)은 record 값 객체의 compact constructor에서 정규화·검증한다 (payment의 `Money`, `BankAccount`). 금액 값 객체는 `common`으로 올리지 않고 모듈마다 두며, 그 모듈을 리팩터링할 때 도입한다. DB 매핑은 `AttributeConverter`. 서비스 사이 메시지·DTO의 금액은 숫자 타입으로 둔다.
- 클래스·enum·record·interface 안에 다른 타입을 선언하지 않는다(`private`·`static` 중첩 포함). 필요한 타입은 최상위 파일로 만든다.
- 행동(메서드)이 없고 값만 옮기는 record를 새로 만들지 않는다. 이미 있는 객체로 대신할 수 있는지 먼저 본다. 계층 경계 데이터(요청·응답·메시지·Command/Result)는 예외다. 상세와 점검은 `orchestrator-domain-design` 스킬.

## 예외

- 도메인 규칙 위반은 **그 모듈이 이미 쓰는 방식**으로 던진다: order·payment 등은 `CustomException(ErrorCode.X)`, member·auction은 `common.exception.BusinessException`을 상속한 전용 예외 클래스. 모듈 안에서 새 방식을 만들지 않는다.

## 시간

- 도메인 메서드 안에서 `LocalDateTime.now()`를 호출하지 않는다. 현재 시각은 인자로 받는다 (`Auction.extendTimeIfNearEnd(now)`, `EmailVerification.isExpiredAt(now)`). 테스트에서 시간을 고정할 수 있어야 하기 때문이다.
- Service 메서드에서 현재 시각은 한 번만 읽어 변수에 담고, 같은 사건(요청 생성, 원장, 상태 변경)에 같은 값을 넘긴다. `timeProvider.now()`를 여러 번 부르면 한 사건의 시각이 어긋난다.

## 분기와 상속

- 타입·상태별 값과 행동은 enum 필드나 메서드로 먼저 푼다. 변형마다 협력 객체나 로직이 크게 달라질 때만 전략 객체로 올린다.
- 코드 재사용 목적의 `extends`는 쓰지 않고 합성한다. JPA `@MappedSuperclass`(공통 필드)와 `BusinessException` 상속은 예외다.

## 의존성

- 협력 객체는 내부 `new` 대신 생성자 주입한다. Service 생성자는 직접 쓰지 않고 `@RequiredArgsConstructor`로 만든다 (`private final` 필드만 주입).
- 도메인의 JPA 어노테이션과 `domain/repository`의 `JpaRepository` 상속은 이 프로젝트 관례로 허용한다. 저장소를 위해 별도 Port를 만들지 않는다.
- DB 외에 **바깥으로 나가는 의존성**(Kafka 발행, Redis, 다른 서비스 HTTP 호출, S3, 외부 API)은 `application/port`에 `~Port` 인터페이스를 두고 `infrastructure`가 구현한다 (order의 `ProductPort` ← `ProductClientAdapter`). Service는 Port만 안다. 다른 서비스와 연결하는 방식이 바뀌어도(HTTP → 같은 프로세스 호출) 어댑터만 바뀌고 Service는 그대로다.
- Port 메서드의 인자·반환 타입은 application이나 domain 타입이다. Kafka 메시지, HTTP 응답 DTO 같은 infrastructure 타입을 Port 시그니처에 노출하지 않는다.

## 추상화는 변형이 둘 이상일 때만

인터페이스·전략·추상 클래스는 아래를 **모두** 만족할 때만 만든다.

- 지금 요구에 서로 다른 구현이 둘 이상 있다. "나중에 붙일 수 있다"는 확정이 아니다.
- 변형이 늘 때 고쳐야 할 분기(if/switch)가 이미 있거나 곧 생긴다.

**예외 — 바깥으로 나가는 Port**: 위 '의존성'의 `~Port`는 구현체가 하나여도 만든다. 변형을 위한 추상화가 아니라 의존 방향을 뒤집기 위한 것이기 때문이다.

**새 기능에 `UseCase` 인터페이스를 만들지 않는다.** Controller → Service는 원래 흐르는 방향이라 인터페이스를 끼워도 얻는 게 없다. Controller는 Service 구체 클래스를 주입받는다. 모든 모듈에서 UseCase 인터페이스를 제거했으므로 Controller·Consumer·Scheduler는 Service를 직접 주입받는다.

원칙에 어긋나는 설계를 발견하면 코드 생성 전에 알리고 대안을 제시한다. 원칙을 타협해야 하면 이유를 밝히고 승인을 받는다.

## 동시성·불변식

- 개수 제한·중복 금지 같은 불변식이 객체 안 검증만으로 보장되는지 확인한다. DB 제약(유니크, `@Version`)이 필요하면 `db-migration` 모듈의 Flyway 마이그레이션이 필요하므로, 임의로 추가하지 말고 제안한다.
