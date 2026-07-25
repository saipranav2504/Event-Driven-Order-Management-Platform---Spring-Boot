package com.portfolio.orders.events;

public record OrderItemEvent(String sku, int quantity, long unitPricePaise) {
}
