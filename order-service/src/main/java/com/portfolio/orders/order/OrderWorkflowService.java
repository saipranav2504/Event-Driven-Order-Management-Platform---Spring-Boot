package com.portfolio.orders.order;

import com.portfolio.orders.events.OrderCreatedEvent;
import com.portfolio.orders.events.OrderItemEvent;
import com.portfolio.orders.events.Topics;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class OrderWorkflowService {
    private final OrderRepository orderRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public OrderWorkflowService(OrderRepository orderRepository, KafkaTemplate<String, Object> kafkaTemplate) {
        this.orderRepository = orderRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    public OrderDocument createOrder(CreateOrderRequest request) {
        long total = request.items().stream()
                .mapToLong(item -> item.unitPricePaise() * item.quantity())
                .sum();

        OrderDocument order = orderRepository.save(new OrderDocument(request.customerId(), request.items(), total));
        OrderCreatedEvent event = new OrderCreatedEvent(
                UUID.randomUUID().toString(),
                order.getId(),
                order.getCustomerId(),
                order.getItems().stream()
                        .map(item -> new OrderItemEvent(item.sku(), item.quantity(), item.unitPricePaise()))
                        .toList(),
                order.getTotalAmountPaise(),
                Instant.now()
        );
        kafkaTemplate.send(Topics.ORDER_CREATED, order.getId(), event); // publish event
        return order;
    }
}
