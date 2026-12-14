package com.flashsale.order;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "orders")
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private String idempotencyKey;
    private Long productId;
    private int quantity;
    private BigDecimal totalAmount;
    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PENDING;
    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    protected Order() {
    }

    public Order(Long userId, String idempotencyKey, Long productId, int quantity, BigDecimal totalAmount) {
        this.userId = userId;
        this.idempotencyKey = idempotencyKey;
        this.productId = productId;
        this.quantity = quantity;
        this.totalAmount = totalAmount;
    }

    void changeStatus(OrderStatus newStatus) { this.status = newStatus; }

    public Long getId() { return id; }
    public Long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public OrderStatus getStatus() { return status; }
}
