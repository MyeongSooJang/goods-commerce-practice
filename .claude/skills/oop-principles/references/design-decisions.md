# 상황별 설계 판단

코드를 쓰기 전에 지금 상황과 맞는 절을 찾아 **신호 → 질문 → 조치** 순서로 따라간다. 코딩 규칙 자체는 `.claude/rules/java-oop.md`에 있고, 여기는 "그 규칙을 지금 어떻게 적용할까"를 정한다. 예시는 이 저장소 코드다.

## 1. 새 규칙이 생겼는데 어디에 둘지 모를 때

**신호**: "~는 ~일 때만 가능하다", "~는 N개까지", "중복되면 안 된다", "~원 이상이어야 한다" 같은 문장이 요구에 있다.

| 질문 | 답이 "예"면 규칙을 둘 곳 |
|---|---|
| 판단에 필요한 값이 값 하나(상태, 금액, 기간)뿐인가? | 그 값의 타입 (`domain/enumtype`의 enum, 값 객체) |
| 한 엔티티의 필드 몇 개로 판단되는가? | 그 엔티티 |
| 여러 자식(개수, 중복, 합계)을 알아야 하는가? | 애그리거트 루트 (예: `Order`가 `OrderItem`들을 보고 판단) |
| DB나 다른 서비스를 봐야만 아는가? | Service가 조회해 **결과만** 도메인 메서드에 넘긴다 |

- 이 저장소 예: 취소 가능 여부는 `OrderItem.canCancel()`, 판매자 본인 확인은 `Product.validateSeller(sellerId)`, 입찰 가능 검사는 `Auction.validatePendingBid(...)`.
- **조치**: 규칙을 정한 객체에 판단·변경 메서드를 만들고, Service는 그 메서드 하나만 부른다. 위반은 그 모듈의 예외 방식으로 던진다.
- **같은 규칙이 이미 있는지 먼저 찾는다.** Request DTO의 `@Valid` 어노테이션은 입력 형식만 본다. 비즈니스 규칙은 도메인에 둔다.

## 2. Service에서 getter로 꺼내 `if`를 쓰고 있을 때

**신호**: `x.getStatus() == ...`, `x.getA() != null && ...`, `x.getEndedAt().isAfter(now)`, 여러 getter를 조합한 조건, getter로 꺼낸 값으로 계산.

**질문**: 이 조건은 x가 자기 상태에 대해 답할 수 있는 질문인가? 대부분 그렇다.

**조치**:
1. 조건에 의도를 드러내는 이름을 붙여 x의 메서드로 옮긴다.
2. 조건 뒤에 상태 변경이 이어지면 판단과 변경을 한 도메인 메서드로 합친다.
3. `a.getB().getC()`를 타고 들어가면 `a`에 의도 메서드를 둔다.

**이 저장소 예 — `AuctionSchedulerService.closeExpiredAuction`**
```java
// 지금: Service가 상태와 시간을 꺼내 판단
if (lockedAuction.getStatus() != AuctionStatus.ONGOING) return;
if (lockedAuction.getEndedAt().isAfter(LocalDateTime.now())) return;
BigDecimal finalPrice = winningBid.getBidPrice();
BigDecimal orderPrice = finalPrice.subtract(BidPolicy.calculateBidFee(finalPrice));

// 원칙대로: 판단과 계산을 도메인에 맡긴다
if (!lockedAuction.isClosableAt(now)) return;
BigDecimal orderPrice = winningBid.orderPriceAfterFee();
```

**하지 않을 것**: getter를 없애려고 응답 변환용 getter까지 지우지 않는다.

## 3. 타입이나 상태에 따라 분기가 갈릴 때

**신호**: `if/else if`, `switch`로 타입·상태별 값이나 행동을 고른다.

진행 순서:
1. **값만 다른가?** (표시 이름, 수수료율, 한도) → enum 필드로 푼다.
2. **행동이 다르지만 한 곳에 모여도 읽히는가?** → enum 메서드 안의 `switch`로 푼다. 상태가 고정이고 거의 늘지 않으면 이걸로 충분하다.
3. **변형마다 협력 객체나 로직이 크게 다르고 변형이 늘어날 확정 요구가 있는가?** → 전략 객체로 올린다. 이때만 인터페이스를 만든다. (예: 결제 수단별 외부 PG 호출이 다르고 두 개 이상 이미 있음)

- 2에서 3으로 올릴 신호: 분기 안에 외부 시스템 호출이 들어가거나, 변형 하나를 추가할 때 같은 `switch`를 여러 곳에서 고쳐야 한다.
- 변형이 하나뿐이면 어느 단계도 거치지 않는다.

## 4. 객체를 협력 객체에 의존시킬 때

**신호**: 클래스 안에서 `new`로 협력 객체를 만든다, 도메인 메서드에서 `LocalDateTime.now()`를 부른다.

**조치**:
- 협력 객체는 생성자로 받는다.
- 시간은 Service에서 한 번 구해 도메인 메서드 인자로 넘긴다 (`auction.extendTimeIfNearEnd(now)`).
- 바깥으로 나가는 의존성(다른 서비스 HTTP 호출, Kafka 발행, Redis, S3)은 `application/port`의 `~Port` 인터페이스 뒤에 둔다. 구현체가 하나여도 만든다.
  ```java
  // application/port/OrderEventPort.java — application 타입만 쓴다
  public interface OrderEventPort {
      void publishOrderConfirmed(Order order);
  }
  // infrastructure/kafka/OrderEventKafkaAdapter.java — Kafka 메시지 변환은 여기서
  public class OrderEventKafkaAdapter implements OrderEventPort { ... }
  ```
- 모듈에 같은 대상의 Port가 이미 있으면 메서드를 더한다. Port를 대상(다른 서비스·시스템) 단위로 두고, 기능마다 새로 만들지 않는다.
- 의존 방향은 `presentation → application → domain ← infrastructure`다. 도메인이 application·presentation을 import하면 책임이 잘못된 곳에 있다는 신호이니 1절로 돌아간다.

## 4-1. Controller와 Service 사이 DTO를 정할 때

| 상황 | 조치 |
|---|---|
| 입력이 값 2~3개 | Service 메서드 인자로 받는다 |
| 입력이 크거나 중첩 구조 | `application/dto`의 record를 Controller가 `@RequestBody`로 그대로 받는다 |
| HTTP 형태와 Service 입력이 실제로 다르다 | 그때만 presentation에 Request를 두고 Controller에서 변환한다 |
| 응답 | Service는 도메인 객체나 result record를 돌려주고, Controller가 필요하면 한 번 변환한다 |

변환 코드가 늘어나는 쪽을 고르기 전에 "형태가 실제로 다른가?"를 먼저 묻는다.

## 5. 공통 코드를 재사용하고 싶을 때

**신호**: 두 클래스에 같은 코드가 있어서 `BaseXxx`나 `abstract class`를 만들고 싶다.

1. **정말 같은 규칙인가, 우연히 닮은 코드인가?** 변경 이유가 다르면 합치지 않는다. 마이크로서비스 모듈 간 중복은 특히 합치지 않는다 (모듈 독립성이 우선).
2. 같은 모듈 안의 같은 규칙이면 별도 객체로 빼서 두 클래스가 가져다 쓴다(합성).
3. 상속은 is-a + 행동 호환일 때만. `@MappedSuperclass`는 필드 공유 용도로만 쓰고 행동을 넣지 않는다.

## 6. "나중에 바꿀 수 있게" 구조를 늘리고 싶을 때

**신호**: 요구에 "확장", "나중에", "다른 방식도"가 들어 있다.

| 사용자 표현 | 취급 |
|---|---|
| "A, B 둘 다 필요해" / "다음 스프린트에 붙인다" | 확정. 변형이 둘이므로 추상화 |
| "나중에 B도 붙일 수 있어" / "확장 생각해서" | 미확정. 현재 변형 하나만 구현하고 `가정: B는 아직 확정 아님`을 설계 요약에 적는다 |

## 7. 설계를 끝낸 뒤 점검할 것

- Service 메서드가 "조회 → 도메인 호출 → 저장/발행"으로만 읽히는가? 비즈니스 `if`나 계산이 남아 있지 않은가?
- 새로 만든 타입이 요구 한 문장당 3개를 넘지 않는가?
- 같은 규칙이 두 곳에 있지 않은가?
- 새 UseCase 인터페이스나 (바깥으로 나가는 Port가 아닌) 구현체 하나짜리 인터페이스를 만들지 않았는가?
- 새로 쓴 application 코드가 presentation·infrastructure를 import하지 않는가?
- 불변식(개수·중복)에 DB 제약이 필요하면 코드 대신 Flyway 마이그레이션을 제안했는가?
