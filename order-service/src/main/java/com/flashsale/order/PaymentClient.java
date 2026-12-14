package com.flashsale.order;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class PaymentClient {
    private static final Logger log = LoggerFactory.getLogger(PaymentClient.class);

    private final RestClient client;
    private final CircuitBreaker breaker;

    public PaymentClient(@Value("${services.payment-url}") String url) {
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();

        // Opens when half of the last 10 calls fail or are slow, then stops calling for 10 seconds
        var config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .slowCallDurationThreshold(Duration.ofSeconds(1))
                .slowCallRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();
        this.breaker = CircuitBreaker.of("payment", config);
        breaker.getEventPublisher().onStateTransition(
                event -> log.warn("Payment circuit breaker: {}", event.getStateTransition()));
    }

    public record Charge(boolean approved) {
    }

    /** The order ID is the idempotency key, so a retry never charges twice. */
    public boolean charge(Long orderId, BigDecimal amount) {
        try {
            return breaker.executeSupplier(() -> client.post().uri("/payments")
                    .body(Map.of("orderId", orderId, "amount", amount))
                    .retrieve().body(Charge.class)).approved();
        } catch (CallNotPermittedException | RestClientException e) {
            throw new UnavailableException("Payment gateway is unavailable", e);
        }
    }

    public String circuitState() {
        return breaker.getState().name();
    }
}
