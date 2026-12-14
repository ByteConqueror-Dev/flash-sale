package com.flashsale.product;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductService {
    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public ProductResponse create(CreateProductRequest r) {
        Product product = new Product(r.name(), r.description(), r.price(), r.saleStartsAt(), r.saleEndsAt());
        return ProductResponse.from(repository.save(product));
    }

    public ProductResponse get(Long id) {
        return repository.findById(id)
                .map(ProductResponse::from)
                .orElseThrow(() -> new NotFoundException("Product " + id + " not found"));
    }

    public List<ProductResponse> list(int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        return repository.findAll(pageable).map(ProductResponse::from).getContent();
    }
}
