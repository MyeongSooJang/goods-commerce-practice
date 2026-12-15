---
paths:
  - "**/src/main/java/**/*.java"
---

# 메서드 이름과 호출부

처음 보는 사람이 호출부만 읽고 무슨 일을 하는지 알 수 있게 짓는다. 하는 일을 한 문장으로 쓰고, 그 문장의 동사와 대상을 이름으로 쓴 뒤 호출부를 소리 내어 읽어 본다. 이름이 실제 동작보다 많거나 적게 말하면 이름이나 메서드를 고친다.

## 이름

- 동사로 시작한다. `process`/`handle`/`doIt`처럼 무엇을 하는지 안 드러나는 이름은 쓰지 않는다. (Kafka 리스너의 `handle`처럼 프레임워크 관례인 경우는 예외)
- 누구나 흔히 쓰는 동사를 쓴다: `create`, `find`, `update`, `delete`, `add`, `remove`, `complete`, `fail`, `cancel`, `refund`, `approve`, `reject`, `validate`, `calculate`. `await`, `return`, `receive`처럼 한 번 더 해석해야 하는 동사는 피한다 (`awaitTransfer` → `startProcessing`, `returnWithdrawal` → `refundWithdrawal`). 같은 동작은 저장소에 이미 쓰인 동사로 맞춘다.
- 잠금을 거는 조회는 이름 끝에 `ForUpdate`를 붙여 호출부에서 잠금이 보이게 한다 (`findByMemberIdForUpdate`). "있는지"만 묻는 조회는 `exists...`로 짓는다.
- 조회는 `find`(`search`/`fetch`/`get` 대신), 판단은 `is/has/can`, 변경은 의도를 드러내는 동사(`cancel`, `changeShippingInfo`)를 쓴다. `setX` 금지.
- `advance`, `proceed`처럼 한 번 더 해석해야 하는 단어 대신 `change`, `start`, `move`를 쓴다. 같은 동작을 가리키는 동사는 한 단어로 통일한다.
- 새 `of`/`from`을 만들지 않는다. 값만 담는 객체는 `new`를 쓰고, 변환·결합처럼 하는 일이 있으면 그 일을 이름에 쓴다 (`ProductResponse.attachImages(product, images)`). 엔티티의 `create(...)`는 예외다.
- 객체를 만드는 정적 팩토리는 `create`로 짓는다. 무엇을 만드는지는 클래스 이름이 말하므로 `createPending`, `startPayment`, `pendingCancel`처럼 상태나 용도를 이름에 붙이지 않는다. 인자가 다른 생성은 `create` 오버로드로 구분한다 (`CardTransaction.create`, `PgPaymentRecord.create`). 만든 뒤 상태를 바꾸는 조합(`createApprovedCancel`)은 하는 일이 이름에 드러나므로 예외다.
- 인자가 말해 주는 정보는 이름에 반복하지 않는다 (`changeStatusTo(next)` → `changeStatus(next)`). `To`/`By`는 인자 타입만으로 대상이 안 드러날 때만 붙인다.
- 인자가 `UUID id`뿐이라 대상이 안 보이면 도메인 객체를 받거나 이름에 대상을 넣는다 (`validateSeller(sellerId)`).
- `Summary`, `Info`, `Data`, `Manager`, `Helper` 같은 모호한 명사를 새 클래스·메서드 이름에 쓰지 않는다.

## 수정하는 메서드의 이름

- 이번 변경에서 **본문이나 시그니처를 고치는 기존 메서드**의 이름이 위 규칙에 어긋나면(동사로 시작하지 않는 `toX`, `of`/`from` 등) 이름도 같이 바꾼다. 요청 범위 안의 작업으로 본다. 호출부는 컴파일 오류로 찾아 함께 바꾼다.
- 이번 변경에서 건드리지 않는 메서드는 이름이 어긋나 있어도 고치지 않고, 보고에 "범위 밖"으로만 적는다.

## 호출부

인자 자리에 긴 식을 겹쳐 넣지 않는다. 단계마다 이름 붙은 변수로 풀어 위에서 아래로 읽히게 한다. 한 줄 람다가 두 줄 이상이 되면 `private` 메서드로 뺀다. 한 번만 쓰이고 새 정보를 주지 않는 변수(`result`, `temp`)는 만들지 않는다.

```java
// 나쁨: 인자 안에 식이 겹쳐 있다
BigDecimal orderPrice = winningBid.getBidPrice().subtract(BidPolicy.calculateBidFee(winningBid.getBidPrice()));

// 좋음: 변수 이름이 의미를 말한다 (더 좋게는 2절처럼 Bid에 맡긴다)
BigDecimal finalPrice = winningBid.getBidPrice();
BigDecimal bidFee = BidPolicy.calculateBidFee(finalPrice);
BigDecimal orderPrice = finalPrice.subtract(bidFee);
```

## 판단과 변경을 섞지 않는다

한 메서드는 한 가지 목적만 한다. 이름에 "그리고"가 필요하면 쪼갠다.

| 목적 | 이름 | 하는 일 |
|---|---|---|
| 판단 | `canCancel()` | true/false만 답한다 |
| 검사 | `validateCancelable()` | 안 되면 예외를 던진다. 상태는 바꾸지 않는다 |
| 변경 | 대입 한 줄 (`this.status = CANCELED;`) | 값만 바꾼다 |

```java
// 좋음: 검사는 이름 있는 메서드로, 변경은 대입 한 줄로
public void cancel() {
    validateCancelable();
    this.status = OrderItemStatus.CANCELED;
}
```

- 대입만 하는 private 헬퍼는 만들지 않는다. 이름이 규칙이나 의도를 설명하는 경우(`validateCancelable`)만 메서드로 뺀다. 외부에서 부르는 public 변경 메서드는 setter 대신 쓰는 통로이자 검증 자리라서 한 줄 대입이어도 둔다.
- 조건이 안 맞을 때 조용히 아무것도 안 하는 변경 메서드를 만들지 않는다. 예외를 던지거나 판단 메서드를 따로 둔다.
- 판단 메서드를 Service에서 이어 부르지 않는다. 판단과 변경을 잇는 일은 도메인 메서드 안에서 한다.
