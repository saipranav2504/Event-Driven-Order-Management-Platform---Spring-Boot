package com.portfolio.orders.notification;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationRepository notificationRepository;

    public NotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @GetMapping
    public List<NotificationDocument> all() {
        return notificationRepository.findAll();
    }

    @GetMapping("/orders/{orderId}")
    public List<NotificationDocument> byOrder(@PathVariable String orderId) {
        return notificationRepository.findByOrderId(orderId);
    }
}
