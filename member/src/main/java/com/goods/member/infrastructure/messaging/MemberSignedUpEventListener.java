package com.goods.member.infrastructure.messaging;

import com.goods.member.application.event.MemberSignedUpEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class MemberSignedUpEventListener {

    private final MemberOutboxPublisher memberOutboxPublisher;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handle(MemberSignedUpEvent event) {
        memberOutboxPublisher.requestRelay();
    }
}
