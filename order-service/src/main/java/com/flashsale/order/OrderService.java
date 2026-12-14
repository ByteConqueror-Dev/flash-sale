package com.flashsale.order;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {
    private final OrderRepository repository;
    private final OutboxRepository outbox;
    private final ProductClient products;
    private final TransactionTemplate transaction;

    public OrderService(OrderRepository repository, OutboxRepository outbox,
                        ProductClient products, TransactionTemplate transaction) {
        this.repository = repository;
        this.outbox = outbox;
        this.products = products;
        this.transaction = transaction;
    }

    public record Result(OrderResponse order, boolean created) {
    }

    public Result place(Long userId, String key, CreateOrderRequest request) {
        var existing = repository.findByUserIdAndIdempotencyKey(userId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        var product = products.get(request.productId());
        Instant now = Instant.now();
        if (now.isBefore(product.saleStartsAt()) || now.isAfter(product.saleEndsAt())) {
            throw new ConflictException("Sale is not active");
        }

        BigDecimal total = product.price().multiply(BigDecimal.valueOf(request.quantity()));
        try {
            Order saved = transaction.execute(status -> {
                Order order = repository.save(new Order(userId, key, request.productId(), request.quantity(), total));
                outbox.save(new OutboxMessage(order.getId()));
                return order;
            });
            return new Result(OrderResponse.from(saved), true);
        } catch (DataIntegrityViolationException e) {
            // Another request with the same key inserted first
            return replay(repository.findByUserIdAndIdempotencyKey(userId, key).orElseThrow(() -> e), request);
        }
    }

    /** Another user's order is reported as not found, so order IDs reveal nothing. */
    public OrderResponse get(Long userId, Long id) {
        return repository.findByIdAndUserId(id, userId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new NotFoundException("Order " + id + " not found"));
    }

    private Result replay(Order order, CreateOrderRequest request) {
        if (!order.getProductId().equals(request.productId()) || order.getQuantity() != request.quantity()) {
            throw new ConflictException("Idempotency-Key was already used for a different request");
        }
        return new Result(OrderResponse.from(order), false);
    }
}
