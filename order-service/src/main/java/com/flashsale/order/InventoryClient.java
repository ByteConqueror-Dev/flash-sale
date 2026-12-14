package com.flashsale.order;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class InventoryClient {
    private final RestClient client;

    public InventoryClient(@Value("${services.inventory-url}") String url) {
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    /** Returns false when there is not enough stock. */
    public boolean reserve(Long orderId, Long productId, int quantity) {
        try {
            client.post().uri("/api/v1/inventory/{id}/reserve", productId)
                    .body(Map.of("quantity", quantity, "orderId", orderId))
                    .retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.Conflict | HttpClientErrorException.NotFound e) {
            return false;
        } catch (RestClientException e) {
            throw new UnavailableException("Inventory service is unavailable", e);
        }
    }

    public void release(Long orderId) {
        try {
            client.delete().uri("/api/v1/reservations/{id}", orderId).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new UnavailableException("Inventory service is unavailable", e);
        }
    }
}
