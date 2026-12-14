package com.flashsale.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Saga: reserve stock, then charge. A failed payment is compensated by returning the stock. */
@Component
public class OrderProcessor {
    private static final Logger log = LoggerFactory.getLogger(OrderProcessor.class);

    private final OrderRepository orders;
    private final InventoryClient inventory;
    private final PaymentClient payments;

    public OrderProcessor(OrderRepository orders, InventoryClient inventory, PaymentClient payments) {
        this.orders = orders;
        this.inventory = inventory;
        this.payments = payments;
    }

    @KafkaListener(topics = KafkaConfig.ORDERS)
    void process(String orderId) {
        var order = orders.findById(Long.valueOf(orderId)).orElse(null);
        if (order == null) {
            return;
        }
        if (order.getStatus() == OrderStatus.PENDING) {
            boolean reserved = inventory.reserve(order.getId(), order.getProductId(), order.getQuantity());
            order.changeStatus(reserved ? OrderStatus.RESERVED : OrderStatus.REJECTED);
            order = orders.save(order);
        }
        // A redelivered message resumes here; finished orders are skipped
        if (order.getStatus() == OrderStatus.RESERVED) {
            boolean approved = payments.charge(order.getId(), order.getTotalAmount());
            if (!approved) {
                inventory.release(order.getId());
            }
            order.changeStatus(approved ? OrderStatus.CONFIRMED : OrderStatus.PAYMENT_FAILED);
            orders.save(order);
        }
    }

    /** Gives up on the order and returns any stock it holds. */
    @KafkaListener(topics = KafkaConfig.DEAD_LETTERS, groupId = "order-service-dlt")
    void failed(String orderId) {
        var order = orders.findById(Long.valueOf(orderId)).orElse(null);
        if (order == null
                || (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.RESERVED)) {
            return;
        }
        log.error("Order {} failed after all retries", orderId);
        inventory.release(order.getId());
        order.changeStatus(order.getStatus() == OrderStatus.PENDING
                ? OrderStatus.FAILED : OrderStatus.PAYMENT_FAILED);
        orders.save(order);
    }
}
