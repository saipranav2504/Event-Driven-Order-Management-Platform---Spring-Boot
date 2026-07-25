package com.portfolio.orders.events;

import java.time.Instant;
import java.util.List;

public record OrderCreatedEvent(
        String eventId,
        String orderId,
        String customerId,
        List<OrderItemEvent> items,
        long totalAmountPaise,
        Instant createdAt
) {
}
