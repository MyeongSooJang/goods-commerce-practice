package com.goods.auction.infrastructure.websocket;

import static org.mockito.Mockito.verify;

import com.goods.auction.application.event.BidFailedEvent;
import com.goods.auction.application.event.BidPlacedEvent;
import com.goods.auction.domain.enumtype.BidFailureReason;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class BidBroadcastListenerTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private BidBroadcastListener listener;

    @Test
    void 이벤트가_들어오면_해당_경매_토픽으로_전송된다() {
        UUID auctionId = UUID.randomUUID();
        BidPlacedEvent event = new BidPlacedEvent(
                auctionId,
                UUID.randomUUID(),
                new BigDecimal("11000"),
                LocalDateTime.now().plusMinutes(30)
        );

        listener.bidPlaced(event);

        verify(messagingTemplate).convertAndSend("/topic/auctions/" + auctionId, event);
    }

    @ParameterizedTest
    @CsvSource({
            "INSUFFICIENT_BALANCE, 입찰에 실패했습니다. 잔액을 확인해주세요.",
            "HIGHER_BID_EXISTS, 입찰에 실패했습니다. 이미 같거나 더 높은 입찰이 있습니다.",
            "UNKNOWN, 입찰에 실패했습니다. 잠시 후 다시 시도해주세요."
    })
    void 입찰이_실패하면_이유에_맞는_안내를_입찰자에게_보낸다(BidFailureReason reason, String expectedMessage) {
        UUID bidderId = UUID.randomUUID();

        listener.bidFailed(new BidFailedEvent(bidderId, reason));

        verify(messagingTemplate).convertAndSend("/topic/users/" + bidderId, (Object) expectedMessage);
    }
}
