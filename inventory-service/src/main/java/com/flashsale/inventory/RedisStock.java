package com.flashsale.inventory;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Fast copy of available stock. PostgreSQL remains the source of truth.
 * If Redis is down, every method degrades so that requests go to the database.
 */
@Component
public class RedisStock {
    private static final Logger log = LoggerFactory.getLogger(RedisStock.class);

    // Lua runs atomically in Redis: -1 = key missing, 0 = not enough stock, 1 = taken
    private static final DefaultRedisScript<Long> TAKE = new DefaultRedisScript<>("""
            local stock = redis.call('GET', KEYS[1])
            if not stock then return -1 end
            if tonumber(stock) < tonumber(ARGV[1]) then return 0 end
            redis.call('DECRBY', KEYS[1], ARGV[1])
            return 1
            """, Long.class);

    // Never create a key from a partial value
    private static final DefaultRedisScript<Long> GIVE_BACK = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then
                return redis.call('INCRBY', KEYS[1], ARGV[1])
            end
            return 0
            """, Long.class);

    public enum Outcome { TAKEN, SOLD_OUT, UNKNOWN }

    private final StringRedisTemplate redis;

    public RedisStock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Outcome take(Long productId, int quantity) {
        try {
            Long result = redis.execute(TAKE, List.of(key(productId)), String.valueOf(quantity));
            if (result == null || result < 0) {
                return Outcome.UNKNOWN;
            }
            return result == 1 ? Outcome.TAKEN : Outcome.SOLD_OUT;
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, using database only: {}", e.getMessage());
            return Outcome.UNKNOWN;
        }
    }

    public void giveBack(Long productId, int quantity) {
        try {
            redis.execute(GIVE_BACK, List.of(key(productId)), String.valueOf(quantity));
        } catch (DataAccessException e) {
            log.warn("Could not return stock to Redis for product {}: {}", productId, e.getMessage());
        }
    }

    public void set(Long productId, int available) {
        try {
            redis.opsForValue().set(key(productId), String.valueOf(available));
        } catch (DataAccessException e) {
            log.warn("Could not cache stock for product {}: {}", productId, e.getMessage());
        }
    }

    public void evict(Long productId) {
        try {
            redis.delete(key(productId));
        } catch (DataAccessException e) {
            log.warn("Could not evict stock for product {}: {}", productId, e.getMessage());
        }
    }

    private static String key(Long productId) {
        return "stock:" + productId;
    }
}
