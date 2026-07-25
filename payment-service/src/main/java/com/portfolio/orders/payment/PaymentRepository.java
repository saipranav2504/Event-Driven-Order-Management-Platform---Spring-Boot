package com.portfolio.orders.payment;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface PaymentRepository extends MongoRepository<PaymentDocument, String> {
    Optional<PaymentDocument> findByOrderId(String orderId);
}
