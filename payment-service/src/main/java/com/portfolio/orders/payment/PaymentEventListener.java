package com.portfolio.orders.payment;

import com.portfolio.orders.events.InventoryReservedEvent;
import com.portfolio.orders.events.PaymentFailedEvent;
import com.portfolio.orders.events.PaymentSucceededEvent;
import com.portfolio.orders.events.Topics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class PaymentEventListener {
    private final PaymentRepository paymentRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final long maxAutoApprovePaise;

    public PaymentEventListener(
            PaymentRepository paymentRepository,
            KafkaTemplate<String, Object> kafkaTemplate,
            @Value("${payment.max-auto-approve-paise}") long maxAutoApprovePaise
    ) {
        this.paymentRepository = paymentRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.maxAutoApprovePaise = maxAutoApprovePaise;
    }

    @KafkaListener(topics = Topics.INVENTORY_RESERVED)
    public void onInventoryReserved(InventoryReservedEvent event) {
        if (paymentRepository.findByOrderId(event.orderId()).isPresent()) {
            return;
        }

        String paymentId = "pay-" + UUID.randomUUID();

        if (event.totalAmountPaise() <= maxAutoApprovePaise) {
            paymentRepository.save(new PaymentDocument(paymentId, event.orderId(), event.totalAmountPaise(), PaymentStatus.SUCCESS, null));
            kafkaTemplate.send(Topics.PAYMENT_SUCCEEDED, event.orderId(), new PaymentSucceededEvent(
                    UUID.randomUUID().toString(),
                    event.orderId(),
                    paymentId,
                    event.totalAmountPaise(),
                    Instant.now()
            ));
            return;
        }

        String reason = "Payment requires manual review above configured threshold";
        paymentRepository.save(new PaymentDocument(paymentId, event.orderId(), event.totalAmountPaise(), PaymentStatus.FAILED, reason));
        kafkaTemplate.send(Topics.PAYMENT_FAILED, event.orderId(), new PaymentFailedEvent(
                UUID.randomUUID().toString(),
                event.orderId(),
                reason,
                Instant.now()
        ));
    }
}
