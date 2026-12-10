package com.goods.settlement.application.port;

import com.goods.settlement.domain.entity.Settlement;
import java.time.LocalDateTime;

/**
 * settlement가 다른 서비스에 알리는 메시지 목록이다.
 * 토픽, 메시지 형식, outbox에 저장할지 바로 보낼지는 구현체가 정한다.
 */
public interface SettlementEventPort {

    /** payment에 정산 지급을 요청한다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void requestPayout(Settlement settlement, LocalDateTime requestedAt);
}
