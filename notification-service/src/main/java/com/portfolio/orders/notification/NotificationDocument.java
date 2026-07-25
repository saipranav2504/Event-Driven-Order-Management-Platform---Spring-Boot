package com.portfolio.orders.notification;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("notifications")
public class NotificationDocument {
    @Id
    private String id;
    private String orderId;
    private String type;
    private String message;
    private Instant createdAt;

    public NotificationDocument() {
    }

    public NotificationDocument(String orderId, String type, String message) {
        this.orderId = orderId;
        this.type = type;
        this.message = message;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
