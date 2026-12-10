package com.goods.order.infrastructure.client;

import com.goods.order.application.dto.DeliveryTrackingDetailResult;
import com.goods.order.application.dto.DeliveryTrackingResult;
import com.goods.order.application.port.TrackingPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.infrastructure.client.dto.response.SweetTrackerResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SweetTrackerClientAdapter implements TrackingPort {

    private final TrackingClient trackingClient;

    @Value("${sweet-tracker.api.key}")
    private String apiKey;

    @Override
    public DeliveryTrackingResult getTrackingInfo(String courierCode, String invoiceNumber) {
        SweetTrackerResponse response = trackingClient.getTrackingInfo(apiKey, courierCode, invoiceNumber);
        if (response == null) {
            throw new CustomException(ErrorCode.EXTERNAL_SERVICE_ERROR);
        }
        return toTrackingResponse(courierCode, invoiceNumber, response);
    }

    private DeliveryTrackingResult toTrackingResponse(
            String courierCode,
            String invoiceNumber,
            SweetTrackerResponse response
    ) {
        List<DeliveryTrackingDetailResult> details =
                Optional.ofNullable(response.trackingDetails())
                        .orElse(List.of())
                        .stream()
                        .map(detail -> new DeliveryTrackingDetailResult(
                                detail.timeString(),
                                detail.where(),
                                detail.kind()
                        ))
                        .toList();
        String currentStatus = details.isEmpty()
                ? null
                : details.get(details.size() - 1).status();

        boolean delivered = "배송완료".equals(currentStatus);
        return new DeliveryTrackingResult(
                courierCode,
                invoiceNumber,
                delivered,
                details
        );
    }
}
