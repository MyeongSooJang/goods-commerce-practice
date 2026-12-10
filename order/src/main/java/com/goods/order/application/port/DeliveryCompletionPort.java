package com.goods.order.application.port;

import java.util.UUID;

/** 배송 시작 뒤 배송 완료 처리를 예약한다. 택배사 배송 완료 웹훅을 대신한다. */
public interface DeliveryCompletionPort {

    void scheduleDeliveryComplete(UUID deliveryId);
}
