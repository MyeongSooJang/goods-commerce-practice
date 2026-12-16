---
paths:
  - "**/application/dto/**/*.java"
  - "**/application/service/**/*.java"
  - "**/infrastructure/messaging/**/*.java"
  - "**/infrastructure/config/*Kafka*.java"
  - "**/presentation/**/*.java"
---

# 요청 객체 검증 규칙

진입 경로가 API(HTTP)와 이벤트(Kafka) 두 가지이므로, 어느 경로로 들어와도 같은 결과가 나오도록 검증 위치를 정한다. Service는 검증하지 않는다.

## 검증 위치

| 검증 | 위치 | API | 이벤트 |
|---|---|---|---|
| 메시지 형식 | 진입 계층 | Request DTO의 `@Valid` | consumer에서 envelope 검증(eventType, source, payload null) |
| 필수값(null 등) | Command의 compact constructor | 같음 | 같음 |
| 비즈니스 규칙(금액, 상태, 합계) | 도메인(Entity, `Money` 등) | 같음 | 같음 |

- Service에는 `validateCommand`, `validateRequest` 같은 검증 메서드를 두지 않는다. 필수값은 Command 생성 시점에 이미 막혔고, 비즈니스 규칙은 도메인이 갖는다.
- Command의 compact constructor는 진입점과 상관없이 같은 안전망이다. API의 `@Valid`는 사용자에게 400 응답 메시지를 주기 위한 것이라 Command 검증과 중복이어도 유지한다.
- 이벤트에는 `@Valid`가 동작하지 않는다. 형식 검증은 consumer가, 필수값 검증은 Command가 맡는다.
- 검증 예외는 해당 모듈의 요청 검증 예외를 쓴다(payment는 `Invalid...RequestException`, 그 외 모듈은 `common`의 `BusinessException` 계열).
- 예시: payment의 `EscrowReleaseCommand`.
- 기존 Command를 한꺼번에 바꾸지 않는다. 그 Command를 쓰는 Service를 정리할 때 함께 옮긴다.

## 검증에 실패한 이벤트

재시도해도 같은 결과가 나오므로 재시도 없이 즉시 DLQ로 보낸다. 로그만 남기고 버리면 원인 추적과 재처리가 불가능하므로 skip하지 않는다.

- 정책은 `common-messaging`의 `DlqErrorHandlerFactory`가 이미 갖고 있다. consumer factory를 만들 때 `notRetryableExceptions`에 Command가 던지는 검증 예외 타입을 등록한다.
  ```java
  factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
          kafkaTemplate,
          KafkaTopics.ORDER_PURCHASE_CONFIRMED_DLQ,
          InvalidOrderPaymentRequestException.class));
  ```
- 등록하지 않으면 검증 실패도 재시도(최대 3회)를 거친 뒤에야 DLQ로 간다. 새 consumer를 만들거나 Command의 예외 타입을 바꿀 때 factory 등록 여부를 함께 확인한다.
- consumer는 검증 예외를 잡아서 다른 예외로 감싸거나 삼키지 않고 그대로 던진다. 일시적 오류(DB 장애 등)도 같은 방식으로 던져 재시도되게 한다.
- DLQ 핸들러가 없는 consumer factory는 DLQ 토픽과 함께 추가한다.
