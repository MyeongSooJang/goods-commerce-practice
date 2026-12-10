package com.goods.order.application.port;

import com.goods.order.application.dto.DeliveryTrackingResult;

public interface TrackingPort {
    DeliveryTrackingResult getTrackingInfo(String courierCode, String invoiceNumber);
}
