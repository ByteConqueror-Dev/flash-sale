package com.flashsale.product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(Long id, String name, String description, BigDecimal price,
                              Instant saleStartsAt, Instant saleEndsAt) {

    static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getPrice(),
                p.getSaleStartsAt(), p.getSaleEndsAt());
    }
}
