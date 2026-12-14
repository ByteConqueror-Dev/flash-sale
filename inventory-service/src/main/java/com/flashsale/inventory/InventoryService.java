package com.flashsale.inventory;

import java.util.concurrent.TimeUnit;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * No class-level transaction: each repository write commits on its own,
 * so a failed commit is visible here and the Redis change can be undone.
 */
@Service
public class InventoryService {
    private final InventoryRepository repository;
    private final RedisStock redisStock;

    private final RedissonClient redisson;
    private final TransactionTemplate transaction;

    public InventoryService(InventoryRepository repository, RedisStock redisStock,
                            RedissonClient redisson, TransactionTemplate transaction) {
        this.repository = repository;
        this.redisStock = redisStock;
        this.redisson = redisson;
        this.transaction = transaction;
    }

    /** Meant to be called before the sale opens. */
    public InventoryResponse setStock(Long productId, int quantity) {
        repository.setStock(productId, quantity);
        redisStock.set(productId, quantity);
        return get(productId);
    }

    public InventoryResponse get(Long productId) {
        return repository.findById(productId)
                .map(InventoryResponse::from)
                .orElseThrow(() -> new NotFoundException("Product " + productId + " has no stock record"));
    }

    public InventoryResponse reserve(Long productId, int quantity, Long orderId) {
        if (orderId == null) {
            return take(productId, quantity, null);
        }
        // A retry can arrive while the first attempt is still running
        RLock lock = redisson.getLock("lock:reservation:" + orderId);
        lock.lock(30, TimeUnit.SECONDS);
        try {
            if (repository.countReservation(orderId, productId, quantity) > 0) {
                return get(productId); // already reserved for this order
            }
            return take(productId, quantity, orderId);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private InventoryResponse take(Long productId, int quantity, Long orderId) {
        var outcome = redisStock.take(productId, quantity);
        if (outcome == RedisStock.Outcome.SOLD_OUT) {
            throw new ConflictException("Insufficient stock"); // the database is not touched
        }

        int updated;
        try {
            // the reservation record and the stock update commit or roll back together
            updated = transaction.execute(status -> {
                if (orderId != null) {
                    repository.recordReservation(orderId, productId, quantity);
                }
                int rows = repository.reserve(productId, quantity);
                if (rows == 0) {
                    status.setRollbackOnly();
                }
                return rows;
            });
        } catch (RuntimeException e) {
            if (outcome == RedisStock.Outcome.TAKEN) {
                redisStock.giveBack(productId, quantity);
            }
            throw e;
        }

        if (updated == 0) {
            redisStock.evict(productId); // cache disagreed with the database
            get(productId);
            throw new ConflictException("Insufficient stock");
        }
        var current = get(productId);
        if (outcome == RedisStock.Outcome.UNKNOWN) {
            redisStock.set(productId, current.available());
        }
        return current;
    }

    public InventoryResponse release(Long productId, int quantity) {
        if (repository.release(productId, quantity) == 0) {
            get(productId);
            throw new ConflictException("Reserved quantity is less than the requested release");
        }
        redisStock.giveBack(productId, quantity);
        return get(productId);
    }

    /** Returns an order's stock. Safe to call repeatedly: only the first call has an effect. */
    public void cancelReservation(Long orderId) {
        RLock lock = redisson.getLock("lock:reservation:" + orderId);
        lock.lock(30, TimeUnit.SECONDS);
        try {
            var item = repository.findReservation(orderId).orElse(null);
            if (item == null) {
                return;
            }
            transaction.executeWithoutResult(status -> {
                if (repository.deleteReservation(orderId) == 1) {
                    repository.release(item.getProductId(), item.getQuantity());
                }
            });
            redisStock.giveBack(item.getProductId(), item.getQuantity());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
