package com.flashsale.order;

import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
public class PaymentController {
    private final PaymentClient payments;

    public PaymentController(PaymentClient payments) {
        this.payments = payments;
    }

    @GetMapping("/api/v1/payments/circuit")
    Map<String, String> circuit() {
        return Map.of("state", payments.circuitState());
    }
}
