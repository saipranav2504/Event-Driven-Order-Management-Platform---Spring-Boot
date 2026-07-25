package com.portfolio.orders.inventory;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ReservationRepository extends MongoRepository<ReservationDocument, String> {
}
