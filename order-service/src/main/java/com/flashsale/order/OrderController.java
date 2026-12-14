package com.flashsale.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<OrderResponse> place(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String key,
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        var result = service.place(userId(jwt), key, request);
        if (!result.created()) {
            return ResponseEntity.ok(result.order());
        }
        // 202: accepted, the client polls GET /orders/{id} for the outcome
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/orders/" + result.order().id()))
                .body(result.order());
    }

    @GetMapping("/{id}")
    OrderResponse get(@PathVariable("id") Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.get(userId(jwt), id);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
