package com.portfolio.orders.order;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document("orders")
public class OrderDocument {
    @Id
    private String id;
    private String customerId;
    private List<OrderItem> items;
    private long totalAmountPaise;
    private OrderStatus status;
    private String failureReason;
    private Instant createdAt;
    private Instant updatedAt;

    public OrderDocument() {
    }

    public OrderDocument(String customerId, List<OrderItem> items, long totalAmountPaise){
        this.customerId = customerId;
        this.items = items;
        this.totalAmountPaise = totalAmountPaise;
        this.status = OrderStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public long getTotalAmountPaise() {
        return totalAmountPaise;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markInventoryReserved() {
        this.status = OrderStatus.INVENTORY_RESERVED;
        this.updatedAt = Instant.now();
    }

    public void confirm() {
        this.status = OrderStatus.CONFIRMED;
        this.updatedAt = Instant.now();
    }

    public void cancel(String reason) {
        this.status = OrderStatus.CANCELLED;
        this.failureReason = reason;
        this.updatedAt = Instant.now();
    }
}
