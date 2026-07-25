package com.portfolio.orders.order;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record OrderItem(
        @NotBlank String sku,
        @Min(1) int quantity,
        @Min(1) long unitPricePaise
) {
}
