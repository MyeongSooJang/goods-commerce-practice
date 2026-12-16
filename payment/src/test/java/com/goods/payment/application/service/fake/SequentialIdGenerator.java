package com.goods.payment.application.service.fake;

import com.goods.payment.domain.service.IdGenerator;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class SequentialIdGenerator extends IdGenerator {

    private final AtomicLong sequence = new AtomicLong();

    @Override
    public UUID generateUuid() {
        return new UUID(7, sequence.incrementAndGet());
    }
}
