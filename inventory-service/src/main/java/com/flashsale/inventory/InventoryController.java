package com.flashsale.inventory;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory/{productId}")
public class InventoryController {
    private final InventoryService service;

    public InventoryController(InventoryService service) {
        this.service = service;
    }

    @PutMapping
    InventoryResponse setStock(@PathVariable("productId") Long productId, @Valid @RequestBody StockRequest request) {
        return service.setStock(productId, request.quantity());
    }

    @GetMapping
    InventoryResponse get(@PathVariable("productId") Long productId) {
        return service.get(productId);
    }

    @PostMapping("/reserve")
    InventoryResponse reserve(@PathVariable("productId") Long productId, @Valid @RequestBody QuantityRequest request) {
        return service.reserve(productId, request.quantity(), request.orderId());
    }

    @PostMapping("/release")
    InventoryResponse release(@PathVariable("productId") Long productId, @Valid @RequestBody QuantityRequest request) {
        return service.release(productId, request.quantity());
    }
}
