package com.portfolio.orders.events;

import java.time.Instant;

public record PaymentSucceededEvent(
        String eventId,
        String orderId,
        String paymentId,
        long amountPaise,
        Instant paidAt
) {
}
