package com.portfolio.orders.inventory;

import com.portfolio.orders.events.OrderItemEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document("reservations")
public class ReservationDocument {
    @Id
    private String orderId;
    private List<OrderItemEvent> items;
    private boolean released;
    private Instant createdAt;

    public ReservationDocument() {
    }

    public ReservationDocument(String orderId, List<OrderItemEvent> items) {
        this.orderId = orderId;
        this.items = items;
        this.createdAt = Instant.now();
    }

    public String getOrderId() {
        return orderId;
    }

    public List<OrderItemEvent> getItems() {
        return items;
    }

    public boolean isReleased() {
        return released;
    }

    public void markReleased() {
        this.released = true;
    }
}
