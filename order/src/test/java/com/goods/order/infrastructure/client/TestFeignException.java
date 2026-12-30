package com.goods.order.infrastructure.client;

import feign.FeignException;

class TestFeignException extends FeignException {

    TestFeignException(int status) {
        super(status, "테스트 응답");
    }
}
