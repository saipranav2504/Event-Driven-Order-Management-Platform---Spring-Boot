package com.portfolio.orders.inventory;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class InventorySeeder implements CommandLineRunner {
    private final StockItemRepository stockItemRepository;

    public InventorySeeder(StockItemRepository stockItemRepository) {
        this.stockItemRepository = stockItemRepository;
    }

    @Override
    public void run(String... args) {
        if (stockItemRepository.count() == 0) {
            stockItemRepository.saveAll(List.of(
                    new StockItem("LAPTOP-14", "14 inch developer laptop", 12),
                    new StockItem("KEYBOARD-MECH", "Mechanical keyboard", 25),
                    new StockItem("MOUSE-WL", "Wireless mouse", 40)
            ));
        }
    }
}
