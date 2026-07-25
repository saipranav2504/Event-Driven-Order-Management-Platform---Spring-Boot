package com.portfolio.orders.inventory;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface StockItemRepository extends MongoRepository<StockItem, String> {
}
