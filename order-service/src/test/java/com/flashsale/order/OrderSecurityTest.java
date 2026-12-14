package com.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Login and ownership rules over real HTTP and PostgreSQL. Kafka is switched off. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"})
@Testcontainers
class OrderSecurityTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void useContainer(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockitoBean ProductClient products;
    @MockitoBean OutboxPublisher publisher;

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void ordersNeedALoginAndAreVisibleOnlyToTheirOwner() throws Exception {
        Instant now = Instant.now();
        when(products.get(1L)).thenReturn(new ProductClient.Product(
                1L, BigDecimal.TEN, now.minus(1, ChronoUnit.HOURS), now.plus(1, ChronoUnit.HOURS)));

        assertThat(placeOrder(null).statusCode()).isEqualTo(401);

        String alice = registerAndLogin("alice");
        String bob = registerAndLogin("bob");

        var aliceOrder = placeOrder(alice);
        assertThat(aliceOrder.statusCode()).isEqualTo(202);
        Number id = JsonPath.read(aliceOrder.body(), "$.id");

        assertThat(getOrder(id, alice).statusCode()).isEqualTo(200);
        assertThat(getOrder(id, bob).statusCode()).isEqualTo(404);
        // Bob reusing Alice's idempotency key gets his own order, not hers
        assertThat(placeOrder(bob).statusCode()).isEqualTo(202);
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        registerAndLogin("carol");

        var response = post("/api/v1/auth/login",
                "{\"username\":\"carol\",\"password\":\"wrong-password\"}", null);

        assertThat(response.statusCode()).isEqualTo(401);
    }

    private String registerAndLogin(String username) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"correct-password\"}";
        assertThat(post("/api/v1/auth/register", body, null).statusCode()).isEqualTo(201);
        return JsonPath.read(post("/api/v1/auth/login", body, null).body(), "$.token");
    }

    private HttpResponse<String> placeOrder(String token) throws IOException, InterruptedException {
        return post("/api/v1/orders", "{\"productId\":1,\"quantity\":1}", token);
    }

    private HttpResponse<String> getOrder(Number id, String token) throws IOException, InterruptedException {
        return send(request("/api/v1/orders/" + id, token).GET());
    }

    private HttpResponse<String> post(String path, String body, String token)
            throws IOException, InterruptedException {
        return send(request(path, token)
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", "same-key")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpRequest.Builder request(String path, String token) {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws IOException, InterruptedException {
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
