package com.flashsale.inventory;

import java.util.concurrent.TimeUnit;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Loads stock into Redis at startup. A distributed lock lets only one instance do it at a time. */
@Component
public class StockWarmup implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StockWarmup.class);

    private final InventoryRepository repository;
    private final RedisStock redisStock;
    private final RedissonClient redisson;

    public StockWarmup(InventoryRepository repository, RedisStock redisStock, RedissonClient redisson) {
        this.repository = repository;
        this.redisStock = redisStock;
        this.redisson = redisson;
    }

    @Override
    public void run(ApplicationArguments args) throws InterruptedException {
        RLock lock = redisson.getLock("lock:stock-warmup");
        if (!lock.tryLock(0, 30, TimeUnit.SECONDS)) {
            log.info("Another instance is warming the cache");
            return;
        }
        try {
            var all = repository.findAll();
            all.forEach(i -> redisStock.set(i.getProductId(), i.getAvailable()));
            log.info("Cache warmup done: {} products", all.size());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
