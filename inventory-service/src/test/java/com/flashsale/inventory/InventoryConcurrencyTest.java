package com.flashsale.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Integration tests against a real PostgreSQL and Redis, started in throwaway Docker containers. */
@SpringBootTest
@Testcontainers
class InventoryConcurrencyTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Container
    static final GenericContainer<?> redis = new GenericContainer<>("redis:8").withExposedPorts(6379);

    @DynamicPropertySource
    static void useContainers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    InventoryService service;

    @Test
    void neverOversellsUnderConcurrentLoad() throws Exception {
        service.setStock(1L, 100);
        var tasks = new ArrayList<Callable<Boolean>>();
        for (long orderId = 1; orderId <= 500; orderId++) {
            long id = orderId;
            tasks.add(() -> {
                try {
                    service.reserve(1L, 1, id);
                    return true;
                } catch (ConflictException soldOut) {
                    return false;
                }
            });
        }

        int reserved = 0;
        try (var pool = Executors.newFixedThreadPool(50)) {
            for (Future<Boolean> result : pool.invokeAll(tasks)) {
                if (result.get()) {
                    reserved++;
                }
            }
        }

        assertThat(reserved).isEqualTo(100);
        assertThat(service.get(1L).available()).isZero();
    }

    @Test
    void reservingTwiceForTheSameOrderTakesStockOnce() {
        service.setStock(2L, 10);

        service.reserve(2L, 3, 1001L);
        service.reserve(2L, 3, 1001L);

        assertThat(service.get(2L).available()).isEqualTo(7);
    }

    @Test
    void cancellingTwiceReturnsStockOnce() {
        service.setStock(3L, 10);
        service.reserve(3L, 4, 1002L);

        service.cancelReservation(1002L);
        service.cancelReservation(1002L);

        assertThat(service.get(3L).available()).isEqualTo(10);
    }
}
