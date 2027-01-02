package com.goods.auction.infrastructure.websocket;

import com.goods.auction.application.event.BidFailedEvent;
import com.goods.auction.application.event.BidPlacedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class BidBroadcastListener {

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void bidPlaced(BidPlacedEvent event) {
        messagingTemplate.convertAndSend("/topic/auctions/" + event.auctionId(), event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void bidFailed(BidFailedEvent event) {
        messagingTemplate.convertAndSend("/topic/users/" + event.bidderId(), event.reason().getBidderMessage());
    }
}
