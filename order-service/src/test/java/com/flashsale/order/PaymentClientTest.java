package com.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs the payment client against a gateway that always answers 503. */
class PaymentClientTest {
    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer gateway;

    @BeforeEach
    void startFailingGateway() throws IOException {
        gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gateway.createContext("/payments", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        gateway.start();
    }

    @AfterEach
    void stopGateway() {
        gateway.stop(0);
    }

    @Test
    void opensTheCircuitAndStopsCallingTheGateway() {
        var client = new PaymentClient("http://127.0.0.1:" + gateway.getAddress().getPort());

        for (int i = 1; i <= 5; i++) {
            long orderId = i;
            assertThatThrownBy(() -> client.charge(orderId, BigDecimal.TEN))
                    .isInstanceOf(UnavailableException.class);
        }
        assertThat(client.circuitState()).isEqualTo("OPEN");

        assertThatThrownBy(() -> client.charge(6L, BigDecimal.TEN))
                .isInstanceOf(UnavailableException.class);
        assertThat(requests.get()).isEqualTo(5); // the sixth call never left the application
    }
}
