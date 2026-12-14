package com.flashsale.order;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** A fake payment gateway for local testing. It would not exist in production. */
@RestController
@RequestMapping("/simulator")
public class SimulatedGatewayController {
    public enum Mode { NORMAL, DECLINE, SLOW, DOWN }

    public record PaymentRequest(Long orderId, BigDecimal amount) {
    }

    private final Map<Long, Boolean> results = new ConcurrentHashMap<>();
    private volatile Mode mode = Mode.NORMAL;

    @PutMapping("/mode")
    Map<String, Mode> setMode(@RequestParam("value") Mode value) {
        this.mode = value;
        return Map.of("mode", value);
    }

    @PostMapping("/payments")
    ResponseEntity<PaymentClient.Charge> pay(@RequestBody PaymentRequest request) throws InterruptedException {
        Mode current = mode;
        if (current == Mode.DOWN) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        if (current == Mode.SLOW) {
            Thread.sleep(5000);
        }
        boolean approved = results.computeIfAbsent(request.orderId(), id -> current != Mode.DECLINE);
        return ResponseEntity.ok(new PaymentClient.Charge(approved));
    }
}
