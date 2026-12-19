package com.goods.settlement.infrastructure.client;

import com.goods.settlement.infrastructure.client.dto.SettlementDepositRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "payment-settlement-client",
        url = "${services.payment.url}",
        path = "/internal/payments"
)
public interface PaymentClient {

    @PostMapping("/settlement-payouts")
    void depositSettlementPayout(@RequestBody SettlementDepositRequest request);
}
