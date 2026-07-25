package com.portfolio.orders.events;

import java.time.Instant;

public record InventoryReservedEvent(
        String eventId,
        String orderId,
        String reservationId,
        long totalAmountPaise,
        Instant reservedAt
) {
}
