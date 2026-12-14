package com.flashsale.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {
    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        ProductResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/products/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    ProductResponse get(@PathVariable("id") Long id) {
        return service.get(id);
    }

    @GetMapping
    List<ProductResponse> list(@RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
                               @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(page, size);
    }
}
