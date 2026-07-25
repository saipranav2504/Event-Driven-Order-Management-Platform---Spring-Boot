package com.portfolio.orders.inventory;

import com.portfolio.orders.events.InventoryFailedEvent;
import com.portfolio.orders.events.InventoryReservedEvent;
import com.portfolio.orders.events.OrderCreatedEvent;
import com.portfolio.orders.events.PaymentFailedEvent;
import com.portfolio.orders.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class InventoryEventListener {
    private final StockItemRepository stockItemRepository;
    private final ReservationRepository reservationRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public InventoryEventListener(
            StockItemRepository stockItemRepository,
            ReservationRepository reservationRepository,
            KafkaTemplate<String, Object> kafkaTemplate
    ) {
        this.stockItemRepository = stockItemRepository;
        this.reservationRepository = reservationRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(topics = Topics.ORDER_CREATED)
    public void onOrderCreated(OrderCreatedEvent event) {
        if (reservationRepository.existsById(event.orderId())) {
            return;
        }

        String unavailableSku = event.items().stream()
                .filter(item -> stockItemRepository.findById(item.sku())
                        .map(stock -> !stock.canReserve(item.quantity()))
                        .orElse(true))
                .map(item -> item.sku())
                .findFirst()
                .orElse(null);

        if (unavailableSku != null) {
            publishFailure(event.orderId(), "Insufficient stock for SKU " + unavailableSku);
            return;
        }

        event.items().forEach(item -> stockItemRepository.findById(item.sku()).ifPresent(stock -> {
            stock.reserve(item.quantity());
            stockItemRepository.save(stock);
        }));
        reservationRepository.save(new ReservationDocument(event.orderId(), event.items()));

        InventoryReservedEvent reserved = new InventoryReservedEvent(
                UUID.randomUUID().toString(),
                event.orderId(),
                "res-" + event.orderId(),
                event.totalAmountPaise(),
                Instant.now()
        );
        kafkaTemplate.send(Topics.INVENTORY_RESERVED, event.orderId(), reserved);
    }

    @KafkaListener(topics = Topics.PAYMENT_FAILED)
    public void onPaymentFailed(PaymentFailedEvent event) {
        reservationRepository.findById(event.orderId())
                .filter(reservation -> !reservation.isReleased())
                .ifPresent(reservation -> {
                    reservation.getItems().forEach(item ->
                            stockItemRepository.findById(item.sku()).ifPresent(stock -> {
                                stock.release(item.quantity());
                                stockItemRepository.save(stock);
                            })
                    );
                    reservation.markReleased();
                    reservationRepository.save(reservation);
                });
    }

    private void publishFailure(String orderId, String reason) {
        InventoryFailedEvent failed = new InventoryFailedEvent(
                UUID.randomUUID().toString(),
                orderId,
                reason,
                Instant.now()
        );
        kafkaTemplate.send(Topics.INVENTORY_FAILED, orderId, failed);
    }
}
