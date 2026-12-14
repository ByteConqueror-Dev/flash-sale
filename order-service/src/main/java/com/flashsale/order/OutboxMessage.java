package com.flashsale.order;

import jakarta.persistence.*;
import java.time.Instant;

/** Written in the same transaction as the order, so an event is never lost if Kafka is down. */
@Entity
@Table(name = "outbox")
public class OutboxMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long orderId;
    @Column(updatable = false)
    private Instant createdAt = Instant.now();
    private Instant sentAt;

    protected OutboxMessage() {
    }

    public OutboxMessage(Long orderId) {
        this.orderId = orderId;
    }

    void markSent() { this.sentAt = Instant.now(); }

    public Long getOrderId() { return orderId; }
}
