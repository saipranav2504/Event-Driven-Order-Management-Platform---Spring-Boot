package com.portfolio.orders.inventory;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stock")
public class InventoryController {
    private final StockItemRepository stockItemRepository;

    public InventoryController(StockItemRepository stockItemRepository) {
        this.stockItemRepository = stockItemRepository;
    }

    @GetMapping
    public List<StockItem> all() {
        return stockItemRepository.findAll();
    }

    @PostMapping
    public StockItem upsert(@RequestBody StockItem item) {
        return stockItemRepository.save(item);
    }
}
