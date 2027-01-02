package com.goods.payment.domain.model;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.EscrowEventType;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.Getter;

/**
 * 에스크로의 보관·환불·정산 완료 사건 묶음이다. 따로 저장하지 않고 에스크로 행에서 매번 만든다.
 */
@Getter
public class EscrowEvents {

    private final List<EscrowEvent> events;

    public EscrowEvents(List<Escrow> escrows) {
        List<EscrowEvent> unsortedEvents = new ArrayList<>();
        for (Escrow escrow : escrows) {
            unsortedEvents.add(createHoldEvent(escrow));
            if (escrow.isRefunded()) {
                unsortedEvents.add(createRefundEvent(escrow));
            }
            if (escrow.isReleased()) {
                unsortedEvents.add(createReleaseEvent(escrow));
            }
        }
        unsortedEvents.sort(Comparator.comparing(EscrowEvent::occurredAt, Comparator.nullsLast(Comparator.naturalOrder())));
        this.events = List.copyOf(unsortedEvents);
    }

    private EscrowEvent createHoldEvent(Escrow escrow) {
        Money heldAmount = escrow.getOriginalAmount();
        return new EscrowEvent(
                createEventId(escrow, EscrowEventType.HOLD),
                escrow.getId(),
                escrow.getOrderId(),
                escrow.getOrderItemId(),
                escrow.getSellerMemberId(),
                EscrowEventType.HOLD,
                heldAmount,
                Money.ZERO,
                heldAmount,
                "에스크로 보관",
                escrow.getCreatedAt()
        );
    }

    private EscrowEvent createRefundEvent(Escrow escrow) {
        Money heldAmount = escrow.getOriginalAmount();
        Money remainingAmount = escrow.getAmount();
        return new EscrowEvent(
                createEventId(escrow, EscrowEventType.REFUND),
                escrow.getId(),
                escrow.getOrderId(),
                escrow.getOrderItemId(),
                escrow.getSellerMemberId(),
                EscrowEventType.REFUND,
                heldAmount.minus(remainingAmount),
                heldAmount,
                remainingAmount,
                "에스크로 환불",
                escrow.getRefundedAt()
        );
    }

    private EscrowEvent createReleaseEvent(Escrow escrow) {
        Money releasedAmount = escrow.getAmount();
        return new EscrowEvent(
                createEventId(escrow, EscrowEventType.RELEASE),
                escrow.getId(),
                escrow.getOrderId(),
                escrow.getOrderItemId(),
                escrow.getSellerMemberId(),
                EscrowEventType.RELEASE,
                releasedAmount,
                releasedAmount,
                releasedAmount,
                describeRelease(escrow),
                escrow.getReleasedAt()
        );
    }

    private String describeRelease(Escrow escrow) {
        return escrow.hasAuctionDeposit() ? "escrow release (경매 보증금 포함)" : "escrow release";
    }

    /**
     * 사건은 저장된 ID가 없으므로 에스크로 ID와 종류로 항상 같은 ID를 만든다.
     */
    private UUID createEventId(Escrow escrow, EscrowEventType eventType) {
        return UUID.nameUUIDFromBytes((escrow.getId() + ":" + eventType).getBytes(StandardCharsets.UTF_8));
    }
}
