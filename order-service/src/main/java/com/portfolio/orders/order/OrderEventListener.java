package com.portfolio.orders.order;

import com.portfolio.orders.events.InventoryFailedEvent;
import com.portfolio.orders.events.InventoryReservedEvent;
import com.portfolio.orders.events.PaymentFailedEvent;
import com.portfolio.orders.events.PaymentSucceededEvent;
import com.portfolio.orders.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderEventListener {
    private final OrderRepository orderRepository;

    public OrderEventListener(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @KafkaListener(topics = Topics.INVENTORY_RESERVED)
    public void onInventoryReserved(InventoryReservedEvent event) {
        orderRepository.findById(event.orderId()).ifPresent(order -> {
            order.markInventoryReserved();
            orderRepository.save(order);
        });
    }

    @KafkaListener(topics = Topics.INVENTORY_FAILED)
    public void onInventoryFailed(InventoryFailedEvent event) {
        orderRepository.findById(event.orderId()).ifPresent(order -> {
            order.cancel(event.reason());
            orderRepository.save(order);
        });
    }

    @KafkaListener(topics = Topics.PAYMENT_SUCCEEDED)
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        orderRepository.findById(event.orderId()).ifPresent(order -> {
            order.confirm();
            orderRepository.save(order);
        });
    }

    @KafkaListener(topics = Topics.PAYMENT_FAILED)
    public void onPaymentFailed(PaymentFailedEvent event) {
        orderRepository.findById(event.orderId()).ifPresent(order -> {
            order.cancel(event.reason());
            orderRepository.save(order);
        });
    }
}
