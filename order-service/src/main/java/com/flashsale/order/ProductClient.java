package com.flashsale.order;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ProductClient {
    private final RestClient client;

    public ProductClient(@Value("${services.product-url}") String url) {
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    public record Product(Long id, BigDecimal price, Instant saleStartsAt, Instant saleEndsAt) {
    }

    public Product get(Long id) {
        try {
            return client.get().uri("/api/v1/products/{id}", id).retrieve().body(Product.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFoundException("Product " + id + " not found");
        } catch (RestClientException e) {
            throw new UnavailableException("Product service is unavailable", e);
        }
    }
}
