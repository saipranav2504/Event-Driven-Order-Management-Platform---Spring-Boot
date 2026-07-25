package com.portfolio.orders.notification;

import com.portfolio.orders.events.InventoryFailedEvent;
import com.portfolio.orders.events.PaymentFailedEvent;
import com.portfolio.orders.events.PaymentSucceededEvent;
import com.portfolio.orders.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventListener {
    private final NotificationRepository notificationRepository;

    public NotificationEventListener(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @KafkaListener(topics = Topics.PAYMENT_SUCCEEDED)
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        notificationRepository.save(new NotificationDocument(
                event.orderId(),
                "ORDER_CONFIRMED",
                "Order " + event.orderId() + " is confirmed. Payment id: " + event.paymentId()
        ));
    }

    @KafkaListener(topics = Topics.PAYMENT_FAILED)
    public void onPaymentFailed(PaymentFailedEvent event) {
        notificationRepository.save(new NotificationDocument(
                event.orderId(),
                "PAYMENT_FAILED",
                "Order " + event.orderId() + " was cancelled because payment failed: " + event.reason()
        ));
    }

    @KafkaListener(topics = Topics.INVENTORY_FAILED)
    public void onInventoryFailed(InventoryFailedEvent event) {
        notificationRepository.save(new NotificationDocument(
                event.orderId(),
                "INVENTORY_FAILED",
                "Order " + event.orderId() + " was cancelled: " + event.reason()
        ));
    }
}
