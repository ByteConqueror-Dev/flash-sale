package com.flashsale.order;

import java.math.BigDecimal;

public record OrderResponse(Long id, Long productId, int quantity, BigDecimal totalAmount, OrderStatus status) {

    static OrderResponse from(Order o) {
        return new OrderResponse(o.getId(), o.getProductId(), o.getQuantity(), o.getTotalAmount(), o.getStatus());
    }
}
