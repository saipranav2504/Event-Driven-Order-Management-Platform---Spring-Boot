package com.portfolio.orders.payment;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("payments")
public class PaymentDocument {
    @Id
    private String id;
    private String orderId;
    private long amountPaise;
    private PaymentStatus status;
    private String reason;
    private Instant createdAt;

    public PaymentDocument() {
    }

    public PaymentDocument(String id, String orderId, long amountPaise, PaymentStatus status, String reason) {
        this.id = id;
        this.orderId = orderId;
        this.amountPaise = amountPaise;
        this.status = status;
        this.reason = reason;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
