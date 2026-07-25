package com.portfolio.orders.order;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderWorkflowService orderWorkflowService;
    private final OrderRepository orderRepository;

    public OrderController(OrderWorkflowService orderWorkflowService, OrderRepository orderRepository) {
        this.orderWorkflowService = orderWorkflowService;
        this.orderRepository = orderRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OrderDocument create(@Valid @RequestBody CreateOrderRequest request) {
        return orderWorkflowService.createOrder(request);
    }

    @GetMapping("/{orderId}")
    public OrderDocument findById(@PathVariable String orderId) {
        return orderRepository.findById(orderId).orElseThrow(OrderNotFoundException::new);
    }

    @GetMapping
    public List<OrderDocument> findAll() {
        return orderRepository.findAll();
    }
}
